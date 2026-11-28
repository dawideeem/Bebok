package com.socialapp.chat;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateGroupChangeRequest(
        @NotNull GroupChangeProposal.Type type,
        Long targetUserId,
        @Size(min = 1, max = 300) String value) {
}
