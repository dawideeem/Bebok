package com.socialapp.chat;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ScratchUpdateRequest(@NotNull Long conversationId, @NotNull Long messageId,
                                   @NotNull @Size(max = 50000) String path) {
}
