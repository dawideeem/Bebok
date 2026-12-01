package com.socialapp.events;

import com.socialapp.user.UserAccount;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "event_posts")
public class EventPost {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private CommunityEvent event;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private UserAccount author;
    @Column(nullable = false, length = 2000)
    private String content;
    private String imagePath;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected EventPost() {}
    public EventPost(CommunityEvent event, UserAccount author, String content, String imagePath) {
        this.event = event;
        this.author = author;
        this.content = content;
        this.imagePath = imagePath;
        this.createdAt = Instant.now();
    }
    public Long getId() { return id; }
    public CommunityEvent getEvent() { return event; }
    public UserAccount getAuthor() { return author; }
    public String getContent() { return content; }
    public String getImagePath() { return imagePath; }
    public Instant getCreatedAt() { return createdAt; }
}
