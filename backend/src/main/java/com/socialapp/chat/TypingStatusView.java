package com.socialapp.chat;

public record TypingStatusView(Long conversationId, String username, boolean typing) {
}
