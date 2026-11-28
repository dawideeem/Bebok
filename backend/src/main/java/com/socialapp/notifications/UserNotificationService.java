package com.socialapp.notifications;

import com.socialapp.follow.UserFollowRepository;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;

@Service
public class UserNotificationService {
    private final UserNotificationRepository notifications;
    private final UserRepository users;
    private final UserFollowRepository follows;
    private final SimpMessagingTemplate messaging;
    private final WebPushService webPush;

    public UserNotificationService(UserNotificationRepository notifications, UserRepository users,
                                   UserFollowRepository follows, SimpMessagingTemplate messaging,
                                   WebPushService webPush) {
        this.notifications = notifications;
        this.users = users;
        this.follows = follows;
        this.messaging = messaging;
        this.webPush = webPush;
    }

    @Transactional
    public void notifyNewUser(UserAccount joinedUser) {
        var recipients = users.findAllByIdNot(joinedUser.getId());
        var created = notifications.saveAll(recipients.stream()
                .map(recipient -> new UserNotification(
                        recipient, joinedUser, UserNotification.Type.NEW_USER_JOINED))
                .toList());
        deliverAfterCommit(created);
    }

    @Transactional
    public void notifyFriendRequest(UserAccount requester, UserAccount recipient, Long requestId) {
        var notification = notifications.save(new UserNotification(
                recipient, requester, UserNotification.Type.FRIEND_REQUEST, requestId, null, null));
        deliverAfterCommit(List.of(notification));
    }

    @Transactional
    public void notifyNewMessage(UserAccount sender, UserAccount recipient, Long conversationId, String content) {
        var preview = content.length() > 150 ? content.substring(0, 147) + "..." : content;
        var notification = notifications.save(new UserNotification(
                recipient, sender, UserNotification.Type.NEW_MESSAGE, null, conversationId, preview));
        deliverAfterCommit(List.of(notification));
        webPush.notifyNewMessageAfterCommit(sender, recipient, conversationId, preview);
    }

    @Transactional
    public void notifyNewPost(UserAccount author) {
        notifyFollowers(author, UserNotification.Type.NEW_POST);
    }

    @Transactional
    public void notifyNewComment(UserAccount author) {
        notifyFollowers(author, UserNotification.Type.NEW_COMMENT);
    }

    @Transactional
    public void notifyCrownTransfer(UserAccount previousHolder, UserAccount newHolder, Long conversationId) {
        if (previousHolder == null || previousHolder.getId().equals(newHolder.getId())) {
            return;
        }
        var notification = notifications.save(new UserNotification(
                previousHolder, newHolder, UserNotification.Type.CROWN_TRANSFERRED,
                null, conversationId, "Przejęto Twoją koronę w grupie."));
        deliverAfterCommit(List.of(notification));
    }

    @Transactional(readOnly = true)
    public List<UserNotificationView> list(UserAccount recipient) {
        return notifications.findTop50ByRecipientAndReadAtIsNullOrderByCreatedAtDesc(recipient).stream()
                .map(UserNotificationView::from)
                .toList();
    }

    @Transactional
    public UserNotificationView markRead(Long id, UserAccount recipient) {
        var notification = notifications.findByIdAndRecipient(id, recipient)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono powiadomienia"));
        if (notification.getReadAt() == null) {
            notification.markRead(Instant.now());
        }
        return UserNotificationView.from(notifications.save(notification));
    }

    @Transactional
    public void clear(UserAccount recipient) {
        notifications.deleteByRecipient(recipient);
    }

    private void deliverAfterCommit(List<UserNotification> created) {
        if (created.isEmpty()) {
            return;
        }
        var deliveries = created.stream()
                .map(notification -> new Delivery(
                        notification.getRecipient().getUsername(),
                        UserNotificationView.from(notification)))
                .toList();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deliveries.forEach(delivery -> messaging.convertAndSendToUser(
                        delivery.username(), "/queue/notifications", delivery.notification()));
            }
        });
    }

    private void notifyFollowers(UserAccount actor, UserNotification.Type type) {
        var created = follows.findByFollowed(actor).stream()
                .map(follow -> follow.getFollower())
                .filter(recipient -> !recipient.getId().equals(actor.getId()))
                .map(recipient -> new UserNotification(recipient, actor, type))
                .toList();
        if (created.isEmpty()) {
            return;
        }

        var saved = notifications.saveAll(created);
        deliverAfterCommit(saved);
        saved.forEach(notification -> webPush.notifyActivityAfterCommit(
                actor, notification.getRecipient(), type));
    }

    private record Delivery(String username, UserNotificationView notification) {
    }
}
