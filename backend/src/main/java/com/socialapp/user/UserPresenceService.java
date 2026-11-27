package com.socialapp.user;

import com.socialapp.friends.FriendshipRepository;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserPresenceService {
    private final UserRepository users;
    private final FriendshipRepository friendships;
    private final SimpMessagingTemplate messaging;
    private final ConcurrentHashMap<String, String> usernamesBySession = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<String>> sessionsByUsername = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> activeConversationBySession = new ConcurrentHashMap<>();

    public UserPresenceService(
            UserRepository users,
            FriendshipRepository friendships,
            SimpMessagingTemplate messaging) {
        this.users = users;
        this.friendships = friendships;
        this.messaging = messaging;
    }

    @EventListener
    @Transactional(readOnly = true)
    public void onSessionConnected(SessionConnectedEvent event) {
        var sessionId = StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
        var user = event.getUser();
        if (sessionId != null && user != null && registerSession(sessionId, user.getName())) {
            broadcast(user.getName());
        }
    }

    @EventListener
    @Transactional(readOnly = true)
    public void onSessionDisconnected(SessionDisconnectEvent event) {
        var username = unregisterSession(event.getSessionId());
        if (username != null) {
            broadcast(username);
        }
    }

    public synchronized void setActiveConversation(String sessionId, String username, Long conversationId) {
        if (sessionId == null || !username.equals(usernamesBySession.get(sessionId))) {
            throw new IllegalArgumentException("Niezarejestrowana sesja czatu");
        }
        if (conversationId == null) {
            activeConversationBySession.remove(sessionId);
        } else {
            activeConversationBySession.put(sessionId, conversationId);
        }
    }

    public boolean isViewingConversation(String username, Long conversationId) {
        if (conversationId == null) {
            return false;
        }
        var sessions = sessionsByUsername.get(username);
        return sessions != null && sessions.stream()
                .anyMatch(sessionId -> conversationId.equals(activeConversationBySession.get(sessionId)));
    }

    @Transactional(readOnly = true)
    public void sync(UserAccount user) {
        friendships.findAcceptedFor(user).stream()
                .map(friendship -> friendship.getRequester().getId().equals(user.getId())
                        ? friendship.getRecipient() : friendship.getRequester())
                .forEach(friend -> send(user.getUsername(), friend.getUsername(), isOnline(friend.getUsername())));
    }

    @Transactional(readOnly = true)
    public boolean isOnline(String username) {
        return hasActiveSession(username)
                && users.findByUsernameIgnoreCase(username)
                .map(user -> user.getAvailability() != PresenceStatus.INVISIBLE)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public void refresh(String username) {
        broadcast(username);
    }

    private synchronized boolean registerSession(String sessionId, String username) {
        var existingUsername = usernamesBySession.putIfAbsent(sessionId, username);
        if (existingUsername != null) {
            return false;
        }
        var sessions = sessionsByUsername.computeIfAbsent(username, ignored -> ConcurrentHashMap.newKeySet());
        return sessions.add(sessionId) && sessions.size() == 1;
    }

    private synchronized String unregisterSession(String sessionId) {
        var username = usernamesBySession.remove(sessionId);
        activeConversationBySession.remove(sessionId);
        if (username == null) {
            return null;
        }
        var sessions = sessionsByUsername.get(username);
        if (sessions != null) {
            sessions.remove(sessionId);
            if (!sessions.isEmpty()) {
                return null;
            }
            sessionsByUsername.remove(username, sessions);
        }
        return username;
    }

    private boolean hasActiveSession(String username) {
        var sessions = sessionsByUsername.get(username);
        return sessions != null && !sessions.isEmpty();
    }

    private void broadcast(String username) {
        users.findByUsernameIgnoreCase(username).ifPresent(user -> {
            var visibleOnline = hasActiveSession(username)
                    && user.getAvailability() != PresenceStatus.INVISIBLE;
            friendships.findAcceptedFor(user).stream()
                    .map(friendship -> friendship.getRequester().getId().equals(user.getId())
                            ? friendship.getRecipient() : friendship.getRequester())
                    .forEach(friend -> send(friend.getUsername(), username, visibleOnline));
        });
    }

    private void send(String recipient, String username, boolean online) {
        messaging.convertAndSendToUser(recipient, "/queue/presence", new PresenceUpdate(username, online));
    }
}
