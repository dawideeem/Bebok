package com.socialapp.chat;

import com.socialapp.user.PublicProfile;

import java.time.Instant;
import java.util.List;

public record ConversationView(
        Long id,
        boolean group,
        String name,
        PublicProfile friend,
        String photoUrl,
        List<PublicProfile> participants,
        String lastMessage,
        Instant updatedAt,
        String crownTitle,
        PublicProfile crownHolder) {
}
