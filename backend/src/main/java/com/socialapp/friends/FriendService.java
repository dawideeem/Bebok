package com.socialapp.friends;

import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import com.socialapp.user.UserPresenceService;
import com.socialapp.notifications.UserNotificationService;
import com.socialapp.follow.UserFollowService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

@Service
public class FriendService {
    private final FriendshipRepository friendships;
    private final UserRepository users;
    private final UserNotificationService notifications;
    private final UserPresenceService presence;
    private final UserFollowService follows;

    public FriendService(FriendshipRepository friendships, UserRepository users,
                         UserNotificationService notifications, UserPresenceService presence,
                         UserFollowService follows) {
        this.friendships = friendships;
        this.users = users;
        this.notifications = notifications;
        this.presence = presence;
        this.follows = follows;
    }

    @Transactional(readOnly = true)
    public List<PublicProfile> listFriends(UserAccount currentUser) {
        return friendships.findAcceptedFor(currentUser).stream()
                .map(friendship -> friendship.getRequester().getId().equals(currentUser.getId())
                        ? friendship.getRecipient() : friendship.getRequester())
                .map(user -> PublicProfile.from(user, presence.isOnline(user.getUsername())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FriendRequestView> listRequests(UserAccount currentUser) {
        return friendships.findPendingFor(currentUser).stream()
                .map(friendship -> {
                    var otherUser = friendship.getRecipient().getId().equals(currentUser.getId())
                            ? friendship.getRequester() : friendship.getRecipient();
                    return FriendRequestView.from(
                            friendship, currentUser, presence.isOnline(otherUser.getUsername()));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PublicProfile> suggestions(UserAccount currentUser) {
        var relatedUserIds = new HashSet<Long>();
        Stream.concat(
                        friendships.findAcceptedFor(currentUser).stream(),
                        friendships.findPendingFor(currentUser).stream())
                .map(friendship -> friendship.getRequester().getId().equals(currentUser.getId())
                        ? friendship.getRecipient() : friendship.getRequester())
                .map(UserAccount::getId)
                .forEach(relatedUserIds::add);

        return users.findTop100ByOrderByCreatedAtDesc().stream()
                .filter(user -> !user.getId().equals(currentUser.getId()))
                .filter(user -> !relatedUserIds.contains(user.getId()))
                .limit(20)
                .map(user -> PublicProfile.from(user, presence.isOnline(user.getUsername())))
                .toList();
    }

    public List<PublicProfile> search(String query, UserAccount currentUser) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        return users.findTop20ByUsernameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(
                        query.trim(), query.trim()).stream()
                .filter(user -> !user.getId().equals(currentUser.getId()))
                .map(user -> PublicProfile.from(user, presence.isOnline(user.getUsername())))
                .toList();
    }

    @Transactional
    public FriendRequestView invite(String username, UserAccount currentUser) {
        var target = users.findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
        if (target.getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Nie możesz zaprosić samego siebie");
        }

        var existing = friendships.findBetween(currentUser, target).stream().findFirst();
        if (existing.isPresent()) {
            var relation = existing.get();
            if (relation.getStatus() == Friendship.Status.ACCEPTED) {
                throw new IllegalArgumentException("Jesteście już znajomymi");
            }
            if (relation.getStatus() == Friendship.Status.PENDING) {
                throw new IllegalArgumentException("Zaproszenie już oczekuje na odpowiedź");
            }
            relation.setRequester(currentUser);
            relation.setRecipient(target);
            relation.setStatus(Friendship.Status.PENDING);
            var saved = friendships.save(relation);
            notifications.notifyFriendRequest(currentUser, target, saved.getId());
            return FriendRequestView.from(saved, currentUser);
        }
        var saved = friendships.save(new Friendship(currentUser, target));
        notifications.notifyFriendRequest(currentUser, target, saved.getId());
        return FriendRequestView.from(saved, currentUser);
    }

    @Transactional
    public FriendRequestView respond(Long requestId, boolean accept, UserAccount currentUser) {
        var request = friendships.findIncomingPending(requestId, currentUser)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono oczekującego zaproszenia"));
        request.setStatus(accept ? Friendship.Status.ACCEPTED : Friendship.Status.DECLINED);
        if (accept) {
            follows.follow(request.getRecipient().getId(), request.getRequester());
            follows.follow(request.getRequester().getId(), request.getRecipient());
        }
        return FriendRequestView.from(friendships.save(request), currentUser);
    }
}
