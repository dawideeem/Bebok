package com.socialapp.notifications;

import com.socialapp.user.PublicProfile;

import java.time.Instant;

public record UserNotificationView(Long id, String type, PublicProfile user, Instant createdAt, boolean read,
                                   Long friendRequestId, Long conversationId, String messagePreview, Long messageId,
                                   Long postId, Long eventId) {
    public static UserNotificationView from(UserNotification notification) {
        return new UserNotificationView(
                notification.getId(),
                notification.getType().name(),
                PublicProfile.from(notification.getActor()),
                notification.getCreatedAt(),
                notification.getReadAt() != null,
                notification.getFriendRequestId(),
                notification.getConversationId(),
                notification.getMessagePreview(),
                notification.getMessageId(),
                notification.getPostId(),
                notification.getEventId());
    }
}
