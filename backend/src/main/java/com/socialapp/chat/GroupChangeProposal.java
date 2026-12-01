package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "group_change_proposals")
public class GroupChangeProposal {
    public enum Type { NICKNAME, GROUP_NAME, GROUP_PHOTO, CROWN_TITLE, YELLOW_CARD }
    public enum Status { PENDING, APPROVED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proposer_id", nullable = false)
    private UserAccount proposer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_user_id")
    private UserAccount targetUser;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(nullable = false, length = 300)
    private String proposedValue;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant resolvedAt;

    protected GroupChangeProposal() {
    }

    public GroupChangeProposal(
            Conversation conversation, UserAccount proposer, UserAccount targetUser,
            Type type, String proposedValue) {
        this.conversation = conversation;
        this.proposer = proposer;
        this.targetUser = targetUser;
        this.type = type;
        this.proposedValue = proposedValue;
    }

    public Long getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public UserAccount getProposer() { return proposer; }
    public UserAccount getTargetUser() { return targetUser; }
    public Type getType() { return type; }
    public Status getStatus() { return status; }
    public String getProposedValue() { return proposedValue; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public boolean isPending() { return status == Status.PENDING; }

    public void approve(Instant resolvedAt) {
        this.status = Status.APPROVED;
        this.resolvedAt = resolvedAt;
    }
}
