package com.socialapp.friends;

import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Validated
@RestController
@RequestMapping("/api")
public class FriendController {
    private final FriendService friends;

    public FriendController(FriendService friends) {
        this.friends = friends;
    }

    @GetMapping("/friends")
    public List<PublicProfile> listFriends(@AuthenticationPrincipal UserAccount user) {
        return friends.listFriends(user);
    }

    @GetMapping("/friend-requests")
    public List<FriendRequestView> listRequests(@AuthenticationPrincipal UserAccount user) {
        return friends.listRequests(user);
    }

    @GetMapping("/users")
    public List<PublicProfile> search(@RequestParam(defaultValue = "") String q,
                                      @AuthenticationPrincipal UserAccount user) {
        return friends.search(q, user);
    }

    @GetMapping("/users/suggestions")
    public List<PublicProfile> suggestions(@AuthenticationPrincipal UserAccount user) {
        return friends.suggestions(user);
    }

    @PostMapping("/friend-requests/{username}")
    public FriendRequestView invite(@PathVariable String username, @AuthenticationPrincipal UserAccount user) {
        return friends.invite(username, user);
    }

    @PostMapping("/friend-requests/{id}/accept")
    public FriendRequestView accept(@PathVariable Long id, @AuthenticationPrincipal UserAccount user) {
        return friends.respond(id, true, user);
    }

    @PostMapping("/friend-requests/{id}/decline")
    public FriendRequestView decline(@PathVariable Long id, @AuthenticationPrincipal UserAccount user) {
        return friends.respond(id, false, user);
    }
}
