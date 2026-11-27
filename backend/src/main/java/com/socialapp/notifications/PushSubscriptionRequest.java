package com.socialapp.notifications;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PushSubscriptionRequest(
        @NotBlank @Size(max = 2048) String endpoint,
        @NotNull @Valid Keys keys) {
    public record Keys(
            @NotBlank @Size(max = 256) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String p256dh,
            @NotBlank @Size(max = 256) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String auth) {
    }
}
