package com.socialapp.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ToggleMessageReactionRequest(@NotBlank @Size(max = 8) String emoji) {
}
