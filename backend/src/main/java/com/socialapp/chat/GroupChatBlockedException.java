package com.socialapp.chat;

import java.time.Instant;

public class GroupChatBlockedException extends IllegalArgumentException {
    public GroupChatBlockedException(Instant until) {
        super("Masz blokadę wysyłania wiadomości do " + until);
    }
}
