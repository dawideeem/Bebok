package com.socialapp.friends;

import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import com.socialapp.user.UserPresenceService;
import com.socialapp.notifications.UserNotificationService;
import com.socialapp.follow.UserFollowService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;

class FriendServiceTest {
    private final FriendshipRepository friendships = mock(FriendshipRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserNotificationService notifications = mock(UserNotificationService.class);
    private final UserPresenceService presence = mock(UserPresenceService.class);
    private final UserFollowService follows = mock(UserFollowService.class);
    private final FriendService service = new FriendService(friendships, users, notifications, presence, follows);

    @Test
    void suggestionsExcludeCurrentUserAndLimitResultsToTwenty() {
        var currentUser = mock(UserAccount.class);
        when(currentUser.getId()).thenReturn(1L);
        when(friendships.findAcceptedFor(currentUser)).thenReturn(List.of());
        when(friendships.findPendingFor(currentUser)).thenReturn(List.of());

        var accounts = new ArrayList<UserAccount>();
        for (long id = 1; id <= 25; id++) {
            var account = mock(UserAccount.class);
            when(account.getId()).thenReturn(id);
            when(account.getUsername()).thenReturn("user" + id);
            when(account.getDisplayName()).thenReturn("User " + id);
            when(account.getBio()).thenReturn("");
            accounts.add(account);
        }
        when(users.findTop100ByOrderByCreatedAtDesc()).thenReturn(accounts);

        var suggestions = service.suggestions(currentUser);

        assertEquals(20, suggestions.size());
        assertFalse(suggestions.stream().anyMatch(profile -> profile.id().equals(currentUser.getId())));
    }

    @Test
    void decliningInvitationDoesNotStartFollowing() {
        var requester = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        when(recipient.getId()).thenReturn(2L);
        var request = new Friendship(requester, recipient);
        when(friendships.findIncomingPending(1L, recipient)).thenReturn(Optional.of(request));
        when(friendships.save(request)).thenReturn(request);

        service.respond(1L, false, recipient);

        verify(follows, never()).follow(any(), any());
        assertEquals(Friendship.Status.DECLINED, request.getStatus());
    }
}
