package com.socialapp.user;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

@Controller
public class PresenceWebSocketController {
    private final UserPresenceService presence;
    private final UserService users;

    public PresenceWebSocketController(UserPresenceService presence, UserService users) {
        this.presence = presence;
        this.users = users;
    }

    @MessageMapping("/presence.sync")
    public void sync(Authentication authentication) {
        presence.sync(users.requireByUsername(authentication.getName()));
    }
}
