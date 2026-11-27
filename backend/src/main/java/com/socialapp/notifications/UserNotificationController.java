package com.socialapp.notifications;

import com.socialapp.user.UserAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class UserNotificationController {
    private final UserNotificationService notifications;

    public UserNotificationController(UserNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<UserNotificationView> list(@AuthenticationPrincipal UserAccount user) {
        return notifications.list(user);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@AuthenticationPrincipal UserAccount user) {
        notifications.clear(user);
    }

    @PostMapping("/{id}/read")
    public UserNotificationView markRead(@PathVariable Long id, @AuthenticationPrincipal UserAccount user) {
        return notifications.markRead(id, user);
    }
}
