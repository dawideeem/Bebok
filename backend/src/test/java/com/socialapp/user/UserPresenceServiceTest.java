package com.socialapp.user;

import com.socialapp.friends.Friendship;
import com.socialapp.friends.FriendshipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;

class UserPresenceServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final FriendshipRepository friendships = mock(FriendshipRepository.class);
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final UserPresenceService presence = new UserPresenceService(users, friendships, messaging);

    @Test
    void remainsOnlineUntilTheLastWebSocketSessionDisconnects() {
        var user = mock(UserAccount.class);
        var friend = mock(UserAccount.class);
        var friendship = mock(Friendship.class);
        when(user.getId()).thenReturn(1L);
        when(user.getUsername()).thenReturn("ada");
        when(user.getAvailability()).thenReturn(PresenceStatus.AVAILABLE);
        when(friend.getId()).thenReturn(2L);
        when(friend.getUsername()).thenReturn("bea");
        when(friend.getAvailability()).thenReturn(PresenceStatus.AVAILABLE);
        when(users.findByUsernameIgnoreCase("ada")).thenReturn(Optional.of(user));
        when(users.findByUsernameIgnoreCase("bea")).thenReturn(Optional.of(friend));
        when(friendships.findAcceptedFor(user)).thenReturn(java.util.List.of(friendship));
        when(friendship.getRequester()).thenReturn(user);
        when(friendship.getRecipient()).thenReturn(friend);

        presence.onSessionConnected(connected("ada-session-1", "ada"));
        presence.onSessionConnected(connected("ada-session-2", "ada"));
        assertTrue(presence.isOnline("ada"));

        presence.onSessionDisconnected(disconnected("ada-session-1"));
        assertTrue(presence.isOnline("ada"));

        presence.onSessionDisconnected(disconnected("ada-session-2"));
        assertFalse(presence.isOnline("ada"));
        verify(messaging).convertAndSendToUser(eq("bea"), eq("/queue/presence"),
                argThat(update -> update instanceof PresenceUpdate presenceUpdate
                        && presenceUpdate.username().equals("ada") && presenceUpdate.online()));
        verify(messaging).convertAndSendToUser(eq("bea"), eq("/queue/presence"),
                argThat(update -> update instanceof PresenceUpdate presenceUpdate
                        && presenceUpdate.username().equals("ada") && !presenceUpdate.online()));
    }

    @Test
    void doesNotExposeInvisibleUsersAsOnline() {
        var user = mock(UserAccount.class);
        var friend = mock(UserAccount.class);
        var friendship = mock(Friendship.class);
        when(user.getId()).thenReturn(1L);
        when(user.getUsername()).thenReturn("ada");
        when(user.getAvailability()).thenReturn(PresenceStatus.INVISIBLE);
        when(friend.getId()).thenReturn(2L);
        when(friend.getUsername()).thenReturn("bea");
        when(users.findByUsernameIgnoreCase("ada")).thenReturn(Optional.of(user));
        when(friendships.findAcceptedFor(user)).thenReturn(java.util.List.of(friendship));
        when(friendship.getRequester()).thenReturn(user);
        when(friendship.getRecipient()).thenReturn(friend);

        presence.onSessionConnected(connected("ada-session", "ada"));

        assertFalse(presence.isOnline("ada"));
        verify(messaging).convertAndSendToUser(eq("bea"), eq("/queue/presence"),
                argThat(update -> update instanceof PresenceUpdate presenceUpdate
                        && presenceUpdate.username().equals("ada") && !presenceUpdate.online()));
    }

    @Test
    void tracksActiveConversationsPerSessionAndClearsThemOnDisconnect() {
        when(users.findByUsernameIgnoreCase("ada")).thenReturn(Optional.empty());
        presence.onSessionConnected(connected("ada-session-1", "ada"));
        presence.onSessionConnected(connected("ada-session-2", "ada"));

        presence.setActiveConversation("ada-session-1", "ada", 7L);
        presence.setActiveConversation("ada-session-2", "ada", 9L);

        assertTrue(presence.isViewingConversation("ada", 7L));
        assertTrue(presence.isViewingConversation("ada", 9L));
        assertFalse(presence.isViewingConversation("ada", 10L));

        presence.onSessionDisconnected(disconnected("ada-session-1"));

        assertFalse(presence.isViewingConversation("ada", 7L));
        assertTrue(presence.isViewingConversation("ada", 9L));
        assertThrows(IllegalArgumentException.class,
                () -> presence.setActiveConversation("unknown-session", "ada", 7L));
    }

    private SessionConnectedEvent connected(String sessionId, String username) {
        var accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setSessionId(sessionId);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        return new SessionConnectedEvent(
                this, message, new UsernamePasswordAuthenticationToken(username, null));
    }

    private SessionDisconnectEvent disconnected(String sessionId) {
        var accessor = StompHeaderAccessor.create(StompCommand.DISCONNECT);
        accessor.setSessionId(sessionId);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        return new SessionDisconnectEvent(this, message, sessionId, CloseStatus.NORMAL);
    }
}
