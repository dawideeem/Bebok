package com.socialapp.post;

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
@Table(name = "post_comment_likes", uniqueConstraints = @UniqueConstraint(
        name = "uk_post_comment_like_user", columnNames = {"comment_id", "user_id"}))
public class PostCommentLike {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comment_id", nullable = false)
    private PostComment comment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected PostCommentLike() {
    }

    public PostCommentLike(PostComment comment, UserAccount user) {
        this.comment = comment;
        this.user = user;
    }

    public Long getId() { return id; }
    public PostComment getComment() { return comment; }
    public UserAccount getUser() { return user; }
    public Instant getCreatedAt() { return createdAt; }
}
