package com.socialapp.admin;

import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRole;

import java.time.Instant;

public record AdminUserView(Long id, String username, String displayName, UserRole role, Instant createdAt) {
    public static AdminUserView from(UserAccount user) {
        return new AdminUserView(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRole(),
                user.getCreatedAt());
    }
}
