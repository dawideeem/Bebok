package com.socialapp.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(@NotBlank @Size(max = 60) String displayName,
                                   @Size(max = 500) String bio) {
}
