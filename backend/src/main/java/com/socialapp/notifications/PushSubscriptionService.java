package com.socialapp.notifications;

import com.socialapp.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

@Service
public class PushSubscriptionService {
    private static final Set<String> EXACT_HOSTS = Set.of(
            "fcm.googleapis.com",
            "web.push.apple.com");

    private final PushSubscriptionRepository subscriptions;

    public PushSubscriptionService(PushSubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Transactional
    public void save(UserAccount user, PushSubscriptionRequest request) {
        validateEndpoint(request.endpoint());
        var existing = subscriptions.findByEndpoint(request.endpoint());
        if (existing.isPresent()) {
            existing.get().update(user, request.keys().p256dh(), request.keys().auth());
            subscriptions.save(existing.get());
            return;
        }
        subscriptions.save(new PushSubscription(
                user, request.endpoint(), request.keys().p256dh(), request.keys().auth()));
    }

    @Transactional
    public void remove(UserAccount user, String endpoint) {
        subscriptions.deleteByUserAndEndpoint(user, endpoint);
    }

    private void validateEndpoint(String endpoint) {
        try {
            var uri = URI.create(endpoint);
            var host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            var trustedPushHost = EXACT_HOSTS.contains(host)
                    || host.endsWith(".push.services.mozilla.com")
                    || host.endsWith(".notify.windows.com");
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !trustedPushHost || uri.getUserInfo() != null) {
                throw new IllegalArgumentException("Adres subskrypcji Web Push jest nieprawidłowy");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Adres subskrypcji Web Push jest nieprawidłowy", exception);
        }
    }
}
