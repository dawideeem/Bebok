package com.socialapp.chat;

import java.time.Instant;
import java.util.List;

public record MessageSearchPage(List<Result> messages, boolean hasMore) {
    public record Result(Long id, String senderUsername, String content, Instant sentAt, String imageUrl) {
        static Result from(ChatMessage message) {
            var imageUrl = message.getImagePath() == null ? null
                    : "/api/chats/" + message.getConversation().getId() + "/messages/"
                    + message.getId() + "/image";
            return new Result(message.getId(), message.isAnonymous() ? null : message.getSender().getUsername(),
                    message.getContent(), message.getSentAt(), imageUrl);
        }
    }
}
