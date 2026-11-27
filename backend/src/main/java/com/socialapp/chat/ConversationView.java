package com.socialapp.chat;

import com.socialapp.user.PublicProfile;

import java.time.Instant;
import java.util.List;

public record ConversationView(
        Long id,
        boolean group,
        String name,
        PublicProfile friend,
        List<PublicProfile> participants,
        String lastMessage,
        Instant updatedAt) {
}
