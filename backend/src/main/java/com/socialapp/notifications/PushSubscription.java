package com.socialapp.notifications;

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
@Table(name = "push_subscriptions")
public class PushSubscription {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false, unique = true, length = 2048)
    private String endpoint;

    @Column(nullable = false, length = 256)
    private String p256dhKey;

    @Column(nullable = false, length = 256)
    private String authKey;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected PushSubscription() {
    }

    public PushSubscription(UserAccount user, String endpoint, String p256dhKey, String authKey) {
        this.user = user;
        this.endpoint = endpoint;
        this.p256dhKey = p256dhKey;
        this.authKey = authKey;
    }

    public Long getId() { return id; }
    public UserAccount getUser() { return user; }
    public String getEndpoint() { return endpoint; }
    public String getP256dhKey() { return p256dhKey; }
    public String getAuthKey() { return authKey; }
    public Instant getCreatedAt() { return createdAt; }

    public void update(UserAccount user, String p256dhKey, String authKey) {
        this.user = user;
        this.p256dhKey = p256dhKey;
        this.authKey = authKey;
    }
}
