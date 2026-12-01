package com.socialapp.events;

import com.socialapp.user.PublicProfile;
import java.time.Instant;
import java.util.List;

public record EventPostPage(List<Post> posts, boolean hasMore) {
    public record Post(Long id, PublicProfile author, String content, String imageUrl, Instant createdAt) {
        public static Post from(EventPost post) {
            return new Post(post.getId(), PublicProfile.from(post.getAuthor()), post.getContent(),
                    post.getImagePath() == null ? null : "/api/events/" + post.getEvent().getId()
                            + "/posts/" + post.getId() + "/image", post.getCreatedAt());
        }
    }
}
