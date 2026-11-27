package com.socialapp.chat;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record TypingStatusRequest(@NotNull @Positive Long conversationId, boolean typing) {
}
