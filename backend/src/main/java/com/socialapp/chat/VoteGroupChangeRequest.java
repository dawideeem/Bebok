package com.socialapp.chat;

import jakarta.validation.constraints.NotNull;

public record VoteGroupChangeRequest(@NotNull Boolean approved) {
}
