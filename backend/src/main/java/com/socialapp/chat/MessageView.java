package com.socialapp.chat;

import java.time.Instant;
import java.util.List;

public record MessageView(Long id, Long conversationId, String senderUsername, String content, Instant sentAt,
                          Instant displayedAt, List<MessageReactionView> reactions, String imageUrl,
                          String audioUrl, List<MessageReaderView> readBy) {
    public static MessageView from(ChatMessage message, List<MessageReactionView> reactions) {
        return from(message, reactions, List.of());
    }

    public static MessageView from(ChatMessage message, List<MessageReactionView> reactions,
                                   List<MessageReaderView> readBy) {
        return new MessageView(message.getId(), message.getConversation().getId(),
                message.getSender().getUsername(), message.getContent(), message.getSentAt(),
                message.getDisplayedAt(), reactions,
                message.getImagePath() == null ? null : "/api/chats/" + message.getConversation().getId()
                        + "/messages/" + message.getId() + "/image",
                message.getAudioPath() == null ? null : "/api/chats/" + message.getConversation().getId()
                        + "/messages/" + message.getId() + "/audio",
                readBy);
    }
}
