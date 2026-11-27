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

@Entity
@Table(name = "chat_message_reactions", uniqueConstraints = @UniqueConstraint(
        name = "uk_chat_message_reaction_user", columnNames = {"message_id", "user_id"}))
public class ChatMessageReaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private ChatMessage message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false, length = 8)
    private String emoji;

    protected ChatMessageReaction() {
    }

    public ChatMessageReaction(ChatMessage message, UserAccount user, String emoji) {
        this.message = message;
        this.user = user;
        this.emoji = emoji;
    }

    public Long getId() { return id; }
    public ChatMessage getMessage() { return message; }
    public UserAccount getUser() { return user; }
    public String getEmoji() { return emoji; }
    public void setEmoji(String emoji) { this.emoji = emoji; }
}
