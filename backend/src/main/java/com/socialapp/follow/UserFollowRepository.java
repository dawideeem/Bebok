package com.socialapp.follow;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserFollowRepository extends JpaRepository<UserFollow, Long> {
    boolean existsByFollowerAndFollowed(UserAccount follower, UserAccount followed);
    List<UserFollow> findByFollowed(UserAccount followed);
    long deleteByFollowerAndFollowed(UserAccount follower, UserAccount followed);
    long deleteByFollowerOrFollowed(UserAccount follower, UserAccount followed);
}
