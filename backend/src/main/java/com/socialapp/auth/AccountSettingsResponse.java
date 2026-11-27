package com.socialapp.auth;

import com.socialapp.user.UserAccount;

public record AccountSettingsResponse(String username, String email) {
    public static AccountSettingsResponse from(UserAccount user) {
        return new AccountSettingsResponse(user.getUsername(), user.getEmail());
    }
}
