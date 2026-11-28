package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
        name = "group_change_votes",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_group_change_vote_user",
                columnNames = {"proposal_id", "user_id"}))
public class GroupChangeVote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proposal_id", nullable = false)
    private GroupChangeProposal proposal;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false)
    private boolean approved;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected GroupChangeVote() {
    }

    public GroupChangeVote(GroupChangeProposal proposal, UserAccount user, boolean approved) {
        this.proposal = proposal;
        this.user = user;
        this.approved = approved;
    }

    public GroupChangeProposal getProposal() { return proposal; }
    public UserAccount getUser() { return user; }
    public boolean isApproved() { return approved; }
}
