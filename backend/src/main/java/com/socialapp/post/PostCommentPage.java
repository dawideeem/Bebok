package com.socialapp.post;

import java.util.List;

public record PostCommentPage(List<PostCommentView> comments, boolean hasMore) {
}
