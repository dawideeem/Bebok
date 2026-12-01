package com.socialapp.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(@NotNull Long conversationId,
                                 @NotBlank @Size(max = 2000) String content,
                                 Boolean scratchCovered,
                                 Boolean anonymous,
                                 Long replyToId) {
    public SendMessageRequest(Long conversationId, String content) {
        this(conversationId, content, false, false, null);
    }

    public SendMessageRequest(Long conversationId, String content, Boolean scratchCovered, Boolean anonymous) {
        this(conversationId, content, scratchCovered, anonymous, null);
    }
}
