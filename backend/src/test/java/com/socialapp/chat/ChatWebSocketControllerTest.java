package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import com.socialapp.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ChatWebSocketControllerTest {
    private final ChatService chats = mock(ChatService.class);
    private final UserService users = mock(UserService.class);
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final ChatWebSocketController controller = new ChatWebSocketController(chats, users, messaging);

    @Test
    void returnsBlockedMessageContentToItsSender() {
        var sender = mock(UserAccount.class);
        var authentication = mock(Authentication.class);
        var request = new SendMessageRequest(9L, "Niewysłana wiadomość", false, false, 42L);
        when(authentication.getName()).thenReturn("ada");
        when(sender.getUsername()).thenReturn("ada");
        when(users.requireByUsername("ada")).thenReturn(sender);
        when(chats.send(request, sender)).thenThrow(new GroupChatBlockedException(Instant.now()));
        controller.send(request, authentication);
        verify(messaging).convertAndSendToUser(eq("ada"), eq("/queue/errors"),
                argThat(payload -> payload instanceof Map<?, ?> data
                        && data.get("conversationId").equals(9L)
                        && data.get("unsentContent").equals("Niewysłana wiadomość")
                        && data.get("replyToId").equals(42L)));
        verifyNoMoreInteractions(messaging);
    }

    @Test
    void sendsTypingStatusOnlyToTheOtherConversationParticipant() {
        var sender = mock(UserAccount.class);
        var authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("ada");
        when(sender.getUsername()).thenReturn("ada");
        when(users.requireByUsername("ada")).thenReturn(sender);
        when(chats.participantUsernames(9L, sender)).thenReturn(List.of("ada", "bea"));

        controller.typing(new TypingStatusRequest(9L, true), authentication);

        verify(messaging).convertAndSendToUser(
                eq("bea"),
                eq("/queue/typing"),
                argThat(payload -> payload instanceof TypingStatusView status
                        && status.conversationId().equals(9L)
                        && status.username().equals("ada")
                        && status.typing()));
        verifyNoMoreInteractions(messaging);
    }

    @Test
    void reportsTheActiveConversationForTheWebSocketSession() {
        var user = mock(UserAccount.class);
        var authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("ada");
        when(users.requireByUsername("ada")).thenReturn(user);

        controller.activeConversation(new ActiveChatRequest(9L), authentication, "session-1");

        verify(chats).updateActiveConversation(9L, user, "session-1");
    }
}
