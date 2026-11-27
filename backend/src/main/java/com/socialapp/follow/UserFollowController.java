package com.socialapp.follow;

import com.socialapp.user.UserAccount;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{userId}/follow")
public class UserFollowController {
    private final UserFollowService follows;

    public UserFollowController(UserFollowService follows) {
        this.follows = follows;
    }

    @GetMapping
    public UserFollowStatus status(
            @PathVariable Long userId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return follows.status(userId, currentUser);
    }

    @PutMapping
    public UserFollowStatus follow(
            @PathVariable Long userId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return follows.follow(userId, currentUser);
    }

    @DeleteMapping
    public UserFollowStatus unfollow(
            @PathVariable Long userId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return follows.unfollow(userId, currentUser);
    }
}
