package com.socialapp.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateStatusRequest(@NotNull PresenceStatus availability, @Size(max = 30) String customStatus) {
}
