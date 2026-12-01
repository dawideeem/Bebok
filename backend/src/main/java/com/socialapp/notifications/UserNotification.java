package com.socialapp.notifications;

import com.socialapp.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "user_notifications")
public class UserNotification {
    public enum Type {
        NEW_USER_JOINED, FRIEND_REQUEST, NEW_MESSAGE, NEW_POST, NEW_COMMENT, CROWN_TRANSFERRED,
        POST_LIKED, COMMENT_LIKED, EVENT_INVITATION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private UserAccount recipient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private UserAccount actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Type type;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant readAt;

    private Long friendRequestId;

    private Long conversationId;

    private Long messageId;

    private Long postId;

    private Long eventId;

    @Column(length = 2000)
    private String messagePreview;

    protected UserNotification() {
    }

    public UserNotification(UserAccount recipient, UserAccount actor, Type type) {
        this(recipient, actor, type, null, null, null);
    }

    public UserNotification(UserAccount recipient, UserAccount actor, Type type, Long friendRequestId,
                           Long conversationId, String messagePreview) {
        this.recipient = recipient;
        this.actor = actor;
        this.type = type;
        this.friendRequestId = friendRequestId;
        this.conversationId = conversationId;
        this.messagePreview = messagePreview;
    }

    public Long getId() { return id; }
    public UserAccount getRecipient() { return recipient; }
    public UserAccount getActor() { return actor; }
    public Type getType() { return type; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public Long getFriendRequestId() { return friendRequestId; }
    public Long getConversationId() { return conversationId; }
    public Long getMessageId() { return messageId; }
    public void setMessageId(Long messageId) { this.messageId = messageId; }
    public Long getPostId() { return postId; }
    public void setPostId(Long postId) { this.postId = postId; }
    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }
    public String getMessagePreview() { return messagePreview; }
    public void markRead(Instant readAt) { this.readAt = readAt; }
}
