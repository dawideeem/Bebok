package com.socialapp.notifications;

import com.socialapp.follow.UserFollowRepository;
import com.socialapp.follow.UserFollow;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;

class UserNotificationServiceTest {
    @Test
    void deliversCommentPostIdOverRealtimeAndPush() {
        var repository = mock(UserNotificationRepository.class);
        var follows = mock(UserFollowRepository.class);
        var messaging = mock(SimpMessagingTemplate.class);
        var push = mock(WebPushService.class);
        var service = new UserNotificationService(repository, mock(UserRepository.class), follows, messaging, push);
        var actor = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        when(actor.getId()).thenReturn(1L);
        when(recipient.getId()).thenReturn(2L);
        when(recipient.getUsername()).thenReturn("owner");
        when(follows.findByFollowed(actor)).thenReturn(List.of(new UserFollow(recipient, actor)));
        when(repository.saveAll(org.mockito.ArgumentMatchers.anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.notifyNewComment(actor, 42L);
            verify(push).notifyActivityAfterCommit(actor, recipient, UserNotification.Type.NEW_COMMENT, 42L);
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
            var delivered = ArgumentCaptor.forClass(UserNotificationView.class);
            verify(messaging).convertAndSendToUser(
                    org.mockito.ArgumentMatchers.eq("owner"),
                    org.mockito.ArgumentMatchers.eq("/queue/notifications"), delivered.capture());
            assertEquals(42L, delivered.getValue().postId());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void removesOnlyDisplayedAndLegacyNotificationsAndPublishesAfterCommit() {
        var repository = mock(UserNotificationRepository.class);
        var messaging = mock(SimpMessagingTemplate.class);
        var service = new UserNotificationService(repository, mock(UserRepository.class),
                mock(UserFollowRepository.class), messaging, mock(WebPushService.class));
        var recipient = mock(UserAccount.class);
        when(recipient.getUsername()).thenReturn("reader");
        var displayed = new UserNotification(recipient, recipient, UserNotification.Type.NEW_MESSAGE);
        var legacy = new UserNotification(recipient, recipient, UserNotification.Type.NEW_MESSAGE);
        ReflectionTestUtils.setField(displayed, "id", 1L);
        ReflectionTestUtils.setField(legacy, "id", 2L);
        when(repository.findByRecipientAndConversationIdAndTypeAndMessageIdIsNull(
                recipient, 7L, UserNotification.Type.NEW_MESSAGE)).thenReturn(List.of(legacy));
        when(repository.findByRecipientAndConversationIdAndTypeAndMessageIdIn(
                recipient, 7L, UserNotification.Type.NEW_MESSAGE, List.of(10L))).thenReturn(List.of(displayed));

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.removeDisplayedMessageNotifications(recipient, 7L, List.of(10L));
            verify(repository).deleteAllInBatch(List.of(legacy, displayed));
            verify(messaging, never()).convertAndSendToUser("reader", "/queue/notification-removals", List.of(2L, 1L));
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
            verify(messaging).convertAndSendToUser("reader", "/queue/notification-removals", List.of(2L, 1L));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
