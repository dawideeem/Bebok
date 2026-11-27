package com.socialapp.notifications;

import com.socialapp.user.UserAccount;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/push")
public class WebPushController {
    private static final Logger logger = LoggerFactory.getLogger(WebPushController.class);

    private final WebPushService webPush;
    private final PushSubscriptionService subscriptions;

    public WebPushController(WebPushService webPush, PushSubscriptionService subscriptions) {
        this.webPush = webPush;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/config")
    public PushConfiguration configuration() {
        return webPush.configuration();
    }

    @PutMapping("/subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveSubscription(@Valid @RequestBody PushSubscriptionRequest request,
                                 @AuthenticationPrincipal UserAccount user) {
        subscriptions.save(user, request);
        logger.info("Saved Web Push subscription for account {} on {}",
                user.getId(), URI.create(request.endpoint()).getHost());
    }

    @DeleteMapping("/subscriptions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeSubscription(@Valid @RequestBody PushSubscriptionEndpointRequest request,
                                   @AuthenticationPrincipal UserAccount user) {
        subscriptions.remove(user, request.endpoint());
    }
}
