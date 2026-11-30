package com.socialapp.notifications;

import com.socialapp.follow.UserFollowRepository;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserNotificationServiceTest {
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
