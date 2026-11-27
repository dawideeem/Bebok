package com.socialapp.chat;

import java.util.List;

public record MessageReactionView(String emoji, List<String> usernames) {
}
