package com.socialapp.post;

import com.socialapp.user.PublicProfile;

import java.time.Instant;

public record PostView(
        Long id,
        PublicProfile author,
        String content,
        String imageUrl,
        Instant createdAt,
        Instant updatedAt,
        long likeCount,
        long commentCount,
        boolean likedByCurrentUser) {
    public static PostView from(
            Post post, long likeCount, long commentCount, boolean likedByCurrentUser) {
        return new PostView(
                post.getId(),
                PublicProfile.from(post.getAuthor()),
                post.getContent(),
                post.getImagePath() == null
                        ? null
                        : "/api/posts/" + post.getId() + "/image",
                post.getCreatedAt(),
                post.getUpdatedAt(),
                likeCount,
                commentCount,
                likedByCurrentUser);
    }
}
