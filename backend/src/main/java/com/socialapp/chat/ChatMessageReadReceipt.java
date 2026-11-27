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
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "chat_message_read_receipts", uniqueConstraints = @UniqueConstraint(
        name = "uk_chat_message_read_receipt_user", columnNames = {"message_id", "user_id"}))
public class ChatMessageReadReceipt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private ChatMessage message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount reader;

    @Column(nullable = false, updatable = false)
    private Instant readAt = Instant.now();

    protected ChatMessageReadReceipt() {
    }

    public ChatMessageReadReceipt(ChatMessage message, UserAccount reader, Instant readAt) {
        this.message = message;
        this.reader = reader;
        this.readAt = readAt;
    }

    public Long getId() { return id; }
    public ChatMessage getMessage() { return message; }
    public UserAccount getReader() { return reader; }
    public Instant getReadAt() { return readAt; }
}
