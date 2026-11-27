package com.socialapp.post;

import java.util.List;

public record PostFeedPage(List<PostView> posts, boolean hasMore) {
}
