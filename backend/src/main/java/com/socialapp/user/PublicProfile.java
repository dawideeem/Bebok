package com.socialapp.user;

import java.time.Instant;

public record PublicProfile(Long id, String username, String displayName, String bio, String photoUrl,
                            PresenceStatus availability, String customStatus, Instant createdAt,
                            boolean online, boolean admin) {
    public static PublicProfile from(UserAccount user) {
        return from(user, false);
    }

    public static PublicProfile from(UserAccount user, boolean online) {
        var availability = user.getAvailability() == PresenceStatus.INVISIBLE
                ? PresenceStatus.OFFLINE : user.getAvailability();
        return create(user, availability, online);
    }

    public static PublicProfile fromOwn(UserAccount user) {
        return create(user, user.getAvailability(),
                user.getAvailability() != PresenceStatus.INVISIBLE);
    }

    private static PublicProfile create(UserAccount user, PresenceStatus availability, boolean online) {
        return new PublicProfile(user.getId(), user.getUsername(), user.getDisplayName(), user.getBio(),
                user.getPhotoPath() == null ? null : "/api/users/" + user.getId() + "/photo",
                availability, user.getCustomStatus(), user.getCreatedAt(), online, user.isAdmin());
    }

    public PublicProfile withDisplayName(String displayName) {
        return new PublicProfile(
                id, username, displayName, bio, photoUrl, availability, customStatus, createdAt, online, admin);
    }
}
