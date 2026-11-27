package com.socialapp.chat;

import java.time.Instant;

public record MessageReaderView(String username, String displayName, Instant readAt) {
    public static MessageReaderView from(ChatMessageReadReceipt receipt) {
        var reader = receipt.getReader();
        return new MessageReaderView(reader.getUsername(), reader.getDisplayName(), receipt.getReadAt());
    }
}
