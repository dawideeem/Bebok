package com.socialapp.friends;

import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;

import java.time.Instant;

public record FriendRequestView(Long id, String direction, String status, PublicProfile user, Instant createdAt) {
    public static FriendRequestView from(Friendship friendship, UserAccount currentUser) {
        return from(friendship, currentUser, false);
    }

    public static FriendRequestView from(Friendship friendship, UserAccount currentUser, boolean online) {
        var incoming = friendship.getRecipient().getId().equals(currentUser.getId());
        var otherUser = incoming ? friendship.getRequester() : friendship.getRecipient();
        return new FriendRequestView(friendship.getId(), incoming ? "INCOMING" : "OUTGOING",
                friendship.getStatus().name(), PublicProfile.from(otherUser, online), friendship.getCreatedAt());
    }
}
