package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import com.socialapp.user.UserService;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

import java.util.Map;
import java.util.HashMap;

@Validated
@Controller
public class ChatWebSocketController {
    private final ChatService chats;
    private final UserService users;
    private final SimpMessagingTemplate messaging;

    public ChatWebSocketController(ChatService chats, UserService users, SimpMessagingTemplate messaging) {
        this.chats = chats;
        this.users = users;
        this.messaging = messaging;
    }

    @MessageMapping("/chat.send")
    public void send(@Valid SendMessageRequest request, Authentication authentication) {
        UserAccount sender = users.requireByUsername(authentication.getName());
        MessageView message;
        try {
            message = chats.send(request, sender);
        } catch (IllegalArgumentException exception) {
            var error = new HashMap<String, Object>();
            error.put("message", exception.getMessage());
            error.put("conversationId", request.conversationId());
            error.put("unsentContent", request.content());
            if (request.replyToId() != null) error.put("replyToId", request.replyToId());
            messaging.convertAndSendToUser(sender.getUsername(), "/queue/errors", error);
            return;
        }
        for (var username : chats.participantUsernames(request.conversationId(), sender)) {
            messaging.convertAndSendToUser(username, "/queue/messages", message);
        }
    }

    @MessageMapping("/chat.typing")
    public void typing(@Valid TypingStatusRequest request, Authentication authentication) {
        UserAccount sender = users.requireByUsername(authentication.getName());
        var status = new TypingStatusView(request.conversationId(), sender.getUsername(), request.typing());
        chats.participantUsernames(request.conversationId(), sender).stream()
                .filter(username -> !username.equalsIgnoreCase(sender.getUsername()))
                .forEach(username -> messaging.convertAndSendToUser(username, "/queue/typing", status));
    }

    @MessageMapping("/chat.scratch")
    public void scratch(@Valid ScratchUpdateRequest request, Authentication authentication) {
        UserAccount user = users.requireByUsername(authentication.getName());
        var message = chats.updateScratch(
                request.conversationId(), request.messageId(), request.path(), user);
        for (var username : chats.participantUsernames(request.conversationId(), user)) {
            messaging.convertAndSendToUser(username, "/queue/messages", message);
        }
    }

    @MessageMapping("/chat.active")
    public void activeConversation(
            ActiveChatRequest request,
            Authentication authentication,
            @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        UserAccount user = users.requireByUsername(authentication.getName());
        chats.updateActiveConversation(request.conversationId(), user, sessionId);
    }

    @MessageExceptionHandler
    public void handleMessageError(Exception exception, Authentication authentication) {
        if (authentication != null) {
            messaging.convertAndSendToUser(authentication.getName(), "/queue/errors",
                    Map.of("message", exception.getMessage() == null ? "Nie udało się wysłać wiadomości" : exception.getMessage()));
        }
    }
}
