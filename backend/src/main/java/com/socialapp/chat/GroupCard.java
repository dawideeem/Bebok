package com.socialapp.chat;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "group_cards")
public class GroupCard {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long conversationId;
    @Column(nullable = false)
    private Long recipientId;
    @Column(nullable = false)
    private Long issuerId;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant blockedUntil;
    @Column(nullable = false)
    private boolean converted;
    @Column(nullable = false)
    private boolean red;

    protected GroupCard() {}

    GroupCard(Long conversationId, Long recipientId, Long issuerId, Instant createdAt,
              Instant blockedUntil, boolean red) {
        this.conversationId = conversationId;
        this.recipientId = recipientId;
        this.issuerId = issuerId;
        this.createdAt = createdAt;
        this.blockedUntil = blockedUntil;
        this.red = red;
        this.converted = red;
    }

    Instant getCreatedAt() { return createdAt; }
    Instant getBlockedUntil() { return blockedUntil; }
    Long getIssuerId() { return issuerId; }
    boolean isConverted() { return converted; }
    boolean isRed() { return red; }
    void convert() { converted = true; }
}
