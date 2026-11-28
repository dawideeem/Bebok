package com.socialapp.chat;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateGroupChatRequest(
        @NotEmpty @Size(min = 2, max = 50) List<@NotNull @Positive Long> memberIds,
        @Size(max = 60) String name,
        @Size(max = 60) String crownTitle) {
}
