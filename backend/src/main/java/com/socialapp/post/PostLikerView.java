package com.socialapp.post;

import com.socialapp.user.UserAccount;

public record PostLikerView(String username, String displayName) {
    public static PostLikerView from(UserAccount user) {
        return new PostLikerView(user.getUsername(), user.getDisplayName());
    }
}
