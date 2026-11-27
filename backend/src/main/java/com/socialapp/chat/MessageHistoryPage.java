package com.socialapp.chat;

import java.util.List;

public record MessageHistoryPage(List<MessageView> messages, boolean hasMore) {
}
