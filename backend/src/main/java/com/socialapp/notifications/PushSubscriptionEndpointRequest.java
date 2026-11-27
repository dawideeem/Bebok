package com.socialapp.notifications;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PushSubscriptionEndpointRequest(@NotBlank @Size(max = 2048) String endpoint) {
}
