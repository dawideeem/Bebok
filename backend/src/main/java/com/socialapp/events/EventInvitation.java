package com.socialapp.events;

import com.socialapp.user.UserAccount;
import jakarta.persistence.*;

@Entity
@Table(name = "event_invitations", uniqueConstraints = @UniqueConstraint(
        name = "uk_event_invitation_user", columnNames = {"event_id", "user_id"}))
public class EventInvitation {
    public enum Status { PENDING, ACCEPTED, DECLINED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private CommunityEvent event;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    protected EventInvitation() {}
    public EventInvitation(CommunityEvent event, UserAccount user) {
        this.event = event;
        this.user = user;
        this.status = Status.PENDING;
    }
    public UserAccount getUser() { return user; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
}
