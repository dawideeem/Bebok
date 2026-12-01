package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

@Entity
@Table(name = "chat_messages")
@BatchSize(size = 32)
public class ChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private UserAccount sender;

    @Column(nullable = false, length = 2000)
    private String content;

    private String imagePath;

    private String audioPath;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ChatMessage replyTo;

    @Column(name = "anonymous_message", nullable = false, columnDefinition = "boolean not null default false")
    private boolean anonymous;

    @Column(name = "scratch_covered", nullable = false, columnDefinition = "boolean not null default false")
    private boolean scratchCovered;

    @Column(name = "scratch_path", columnDefinition = "TEXT")
    private String scratchPath;

    @Column(nullable = false, updatable = false)
    private Instant sentAt = Instant.now();

    private Instant displayedAt;

    protected ChatMessage() {
    }

    public ChatMessage(Conversation conversation, UserAccount sender, String content) {
        this(conversation, sender, content, null);
    }

    public ChatMessage(Conversation conversation, UserAccount sender, String content, String imagePath) {
        this(conversation, sender, content, imagePath, null);
    }

    public ChatMessage(Conversation conversation, UserAccount sender, String content,
                       String imagePath, String audioPath) {
        this(conversation, sender, content, imagePath, audioPath, false, false);
    }

    public ChatMessage(Conversation conversation, UserAccount sender, String content,
                       String imagePath, String audioPath, boolean anonymous,
                       boolean scratchCovered) {
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
        this.imagePath = imagePath;
        this.audioPath = audioPath;
        this.anonymous = anonymous;
        this.scratchCovered = scratchCovered;
    }

    public Long getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public UserAccount getSender() { return sender; }
    public String getContent() { return content; }
    public String getImagePath() { return imagePath; }
    public String getAudioPath() { return audioPath; }
    public ChatMessage getReplyTo() { return replyTo; }
    public void setReplyTo(ChatMessage replyTo) { this.replyTo = replyTo; }
    public boolean isAnonymous() { return anonymous; }
    public boolean isScratchCovered() { return scratchCovered; }
    public String getScratchPath() { return scratchPath; }
    public Instant getSentAt() { return sentAt; }
    public Instant getDisplayedAt() { return displayedAt; }
    public void markDisplayed(Instant displayedAt) { this.displayedAt = displayedAt; }
    public void updateScratchPath(String scratchPath) { this.scratchPath = scratchPath; }
}
