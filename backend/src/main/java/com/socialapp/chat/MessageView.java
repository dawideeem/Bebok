package com.socialapp.chat;

import java.time.Instant;
import java.util.List;

public record MessageView(Long id, Long conversationId, String senderUsername, String content, Instant sentAt,
                          Instant displayedAt, List<MessageReactionView> reactions, String imageUrl,
                          String audioUrl, List<MessageReaderView> readBy, boolean anonymous,
                          boolean scratchCovered, String scratchPath,
                          String crownTitle, String crownHolderUsername, ReplyView replyTo) {
    public record ReplyView(Long id, String senderUsername, String preview) {
        static ReplyView from(ChatMessage message) {
            if (message == null) return null;
            String preview;
            if (message.isScratchCovered()) {
                preview = "Zdrapka";
            } else if (!message.getContent().isBlank()) {
                preview = message.getContent().codePoints().limit(120)
                        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
            } else if (message.getImagePath() != null) {
                preview = "Zdjęcie";
            } else {
                preview = "Głosówka";
            }
            return new ReplyView(message.getId(),
                    message.isAnonymous() ? null : message.getSender().getUsername(), preview);
        }
    }
    public static MessageView from(ChatMessage message, List<MessageReactionView> reactions) {
        return from(message, reactions, List.of());
    }

    public static MessageView from(ChatMessage message, List<MessageReactionView> reactions,
                                   List<MessageReaderView> readBy) {
        var conversation = message.getConversation();
        return new MessageView(message.getId(), conversation.getId(),
                message.isAnonymous() ? null : message.getSender().getUsername(), message.getContent(), message.getSentAt(),
                message.getDisplayedAt(), reactions,
                message.getImagePath() == null ? null : "/api/chats/" + conversation.getId()
                        + "/messages/" + message.getId() + "/image",
                message.getAudioPath() == null ? null : "/api/chats/" + conversation.getId()
                        + "/messages/" + message.getId() + "/audio",
                readBy, message.isAnonymous(), message.isScratchCovered(), message.getScratchPath(),
                conversation.getCrownTitle(),
                conversation.getCrownHolder() == null ? null : conversation.getCrownHolder().getUsername(),
                ReplyView.from(message.getReplyTo()));
    }
}
