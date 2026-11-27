package com.socialapp.post;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddPostCommentRequest(@NotBlank @Size(max = 1000) String content) {
}
