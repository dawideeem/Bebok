package com.socialapp.chat;

public record GroupChangeEvent(GroupChangeProposalView proposal, Long conversationId) {
}
