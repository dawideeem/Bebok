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

import java.time.Instant;

@Entity
@Table(name = "chat_messages")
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
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
        this.imagePath = imagePath;
        this.audioPath = audioPath;
    }

    public Long getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public UserAccount getSender() { return sender; }
    public String getContent() { return content; }
    public String getImagePath() { return imagePath; }
    public String getAudioPath() { return audioPath; }
    public Instant getSentAt() { return sentAt; }
    public Instant getDisplayedAt() { return displayedAt; }
    public void markDisplayed(Instant displayedAt) { this.displayedAt = displayedAt; }
}
