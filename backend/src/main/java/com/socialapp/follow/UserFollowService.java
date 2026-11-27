package com.socialapp.follow;

import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserFollowService {
    private final UserFollowRepository follows;
    private final UserRepository users;

    public UserFollowService(UserFollowRepository follows, UserRepository users) {
        this.follows = follows;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public UserFollowStatus status(Long followedId, UserAccount follower) {
        var followed = requireUser(followedId);
        return new UserFollowStatus(
                !follower.getId().equals(followed.getId())
                        && follows.existsByFollowerAndFollowed(follower, followed));
    }

    @Transactional
    public UserFollowStatus follow(Long followedId, UserAccount follower) {
        var followed = requireUser(followedId);
        ensureNotSelf(follower, followed);
        if (!follows.existsByFollowerAndFollowed(follower, followed)) {
            follows.save(new UserFollow(follower, followed));
        }
        return new UserFollowStatus(true);
    }

    @Transactional
    public UserFollowStatus unfollow(Long followedId, UserAccount follower) {
        var followed = requireUser(followedId);
        ensureNotSelf(follower, followed);
        follows.deleteByFollowerAndFollowed(follower, followed);
        return new UserFollowStatus(false);
    }

    private UserAccount requireUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
    }

    private void ensureNotSelf(UserAccount follower, UserAccount followed) {
        if (follower.getId().equals(followed.getId())) {
            throw new IllegalArgumentException("Nie możesz obserwować samego siebie");
        }
    }
}
