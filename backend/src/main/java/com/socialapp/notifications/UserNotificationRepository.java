package com.socialapp.notifications;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {
    List<UserNotification> findTop50ByRecipientAndReadAtIsNullOrderByCreatedAtDesc(UserAccount recipient);
    Optional<UserNotification> findByIdAndRecipient(Long id, UserAccount recipient);
    long deleteByRecipient(UserAccount recipient);
    long deleteByRecipientOrActor(UserAccount recipient, UserAccount actor);
    long deleteByConversationIdIn(List<Long> conversationIds);
    List<UserNotification> findByEventId(Long eventId);
    List<UserNotification> findByRecipientAndConversationIdAndTypeAndMessageIdIn(
            UserAccount recipient, Long conversationId, UserNotification.Type type, List<Long> messageIds);
    List<UserNotification> findByRecipientAndConversationIdAndTypeAndMessageIdIsNull(
            UserAccount recipient, Long conversationId, UserNotification.Type type);
}
