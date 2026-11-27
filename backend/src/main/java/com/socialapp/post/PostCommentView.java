package com.socialapp.post;

import com.socialapp.user.PublicProfile;

import java.time.Instant;

public record PostCommentView(
        Long id,
        PublicProfile author,
        String content,
        Instant createdAt,
        long likeCount,
        boolean likedByCurrentUser) {
    public static PostCommentView from(PostComment comment, long likeCount, boolean likedByCurrentUser) {
        return new PostCommentView(
                comment.getId(),
                PublicProfile.from(comment.getAuthor()),
                comment.getContent(),
                comment.getCreatedAt(),
                likeCount,
                likedByCurrentUser);
    }
}
