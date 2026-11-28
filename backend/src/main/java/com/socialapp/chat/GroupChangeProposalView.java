package com.socialapp.chat;

import com.socialapp.user.PublicProfile;

import java.time.Instant;

public record GroupChangeProposalView(
        Long id,
        String type,
        String status,
        String proposedValue,
        String photoUrl,
        PublicProfile proposer,
        PublicProfile targetUser,
        Instant createdAt,
        long approvals,
        long rejections,
        Boolean ownVote) {
}
