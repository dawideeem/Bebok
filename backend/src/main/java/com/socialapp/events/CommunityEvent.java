package com.socialapp.events;

import com.socialapp.user.UserAccount;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "community_events")
public class CommunityEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organizer_id", nullable = false)
    private UserAccount organizer;
    @Column(nullable = false, length = 120)
    private String title;
    @Column(nullable = false, length = 2000)
    private String description;
    @Column(nullable = false, length = 255)
    private String location;
    @Column(nullable = false)
    private Instant startsAt;
    private String coverPath;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected CommunityEvent() {}

    public CommunityEvent(UserAccount organizer, String title, String description, String location, Instant startsAt) {
        this.organizer = organizer;
        this.title = title;
        this.description = description;
        this.location = location;
        this.startsAt = startsAt;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public UserAccount getOrganizer() { return organizer; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public Instant getStartsAt() { return startsAt; }
    public String getCoverPath() { return coverPath; }
    public void setCoverPath(String coverPath) { this.coverPath = coverPath; }
}
