package com.socialapp.notifications;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.socialapp.user.UserAccount;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushAsyncService;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.jose4j.lang.JoseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.util.Locale;
import java.util.Map;

@Service
public class WebPushService {
    private static final Logger logger = LoggerFactory.getLogger(WebPushService.class);
    private static final int TIME_TO_LIVE_SECONDS = 24 * 60 * 60;

    private final PushSubscriptionRepository subscriptions;
    private final ObjectMapper objectMapper;
    private final String publicKey;
    private final PushAsyncService sender;

    public WebPushService(
            PushSubscriptionRepository subscriptions,
            ObjectMapper objectMapper,
            @Value("${app.push.vapid.public-key:}") String publicKey,
            @Value("${app.push.vapid.private-key:}") String privateKey,
            @Value("${app.push.vapid.subject:}") String subject) {
        this.subscriptions = subscriptions;
        this.objectMapper = objectMapper;
        this.publicKey = publicKey.trim();
        var normalizedPrivateKey = privateKey.trim();
        var normalizedSubject = subject == null ? "" : subject.trim();
        if (this.publicKey.isEmpty() && normalizedPrivateKey.isEmpty()) {
            this.sender = null;
        } else if (this.publicKey.isEmpty() || normalizedPrivateKey.isEmpty()) {
            throw new IllegalStateException("Oba klucze VAPID muszą być skonfigurowane jednocześnie");
        } else {
            validateVapidSubject(normalizedSubject);
            try {
                Security.addProvider(new BouncyCastleProvider());
                this.sender = new PushAsyncService(this.publicKey, normalizedPrivateKey, normalizedSubject);
            } catch (GeneralSecurityException exception) {
                throw new IllegalStateException("Nieprawidłowa konfiguracja kluczy VAPID", exception);
            }
        }
    }

    static void validateVapidSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            throw invalidVapidSubject();
        }

        final URI uri;
        try {
            uri = URI.create(subject);
        } catch (IllegalArgumentException exception) {
            throw invalidVapidSubject();
        }

        if ("mailto".equalsIgnoreCase(uri.getScheme())) {
            var address = uri.getSchemeSpecificPart().split("\\?", 2)[0];
            var atIndex = address.lastIndexOf('@');
            if (atIndex > 0 && atIndex < address.length() - 1
                    && isPublicHost(address.substring(atIndex + 1))) {
                return;
            }
        } else if ("https".equalsIgnoreCase(uri.getScheme())
                && uri.getHost() != null
                && uri.getUserInfo() == null
                && isPublicHost(uri.getHost())) {
            return;
        }
        throw invalidVapidSubject();
    }

    private static boolean isPublicHost(String host) {
        var normalizedHost = host.toLowerCase(Locale.ROOT);
        return normalizedHost.contains(".")
                && !normalizedHost.equals("localhost")
                && !normalizedHost.endsWith(".localhost")
                && !normalizedHost.endsWith(".local");
    }

    private static IllegalStateException invalidVapidSubject() {
        return new IllegalStateException(
                "PUSH_VAPID_SUBJECT musi być publicznym adresem mailto: lub HTTPS, gdy skonfigurowano klucze Web Push");
    }

    public PushConfiguration configuration() {
        return new PushConfiguration(sender != null, sender == null ? null : publicKey);
    }

    public void notifyNewMessageAfterCommit(
            UserAccount sender, UserAccount recipient, Long conversationId, String messagePreview) {
        if (this.sender == null) {
            return;
        }
        var delivery = new NewMessageDelivery(
                recipient.getId(), sender.getDisplayName(), messagePreview, conversationId);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            sendNewMessage(delivery);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sendNewMessage(delivery);
            }
        });
    }

    public void notifyActivityAfterCommit(
            UserAccount actor, UserAccount recipient, UserNotification.Type type, Long postId) {
        if (sender == null) {
            return;
        }
        var delivery = new ActivityDelivery(
                recipient.getId(), actor.getDisplayName(), actor.getUsername(), type, postId);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            sendActivity(delivery);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sendActivity(delivery);
            }
        });
    }

    private void sendNewMessage(NewMessageDelivery delivery) {
        var payload = createPayload(
                objectMapper, delivery.senderDisplayName(), delivery.messagePreview(), delivery.conversationId());
        sendToUser(delivery.recipientId(), payload);
    }

    private void sendActivity(ActivityDelivery delivery) {
        var payload = createActivityPayload(
                objectMapper, delivery.displayName(), delivery.username(), delivery.type(), delivery.postId());
        sendToUser(delivery.recipientId(), payload);
    }

    private void sendToUser(Long recipientId, String payload) {
        var recipientSubscriptions = subscriptions.findAllByUser_Id(recipientId);
        if (recipientSubscriptions.isEmpty()) {
            logger.warn("No Web Push subscriptions found for recipient {}", recipientId);
            return;
        }
        recipientSubscriptions.forEach(subscription -> send(subscription, payload));
    }

    static String createPayload(
            ObjectMapper objectMapper, String senderDisplayName, String messagePreview, Long conversationId) {
        var notification = Map.of(
                "title", "Wiadomość od " + senderDisplayName,
                "body", messagePreview,
                "icon", "/icons/icon-192x192.png",
                "badge", "/icons/icon-96x96.png",
                "data", Map.of("onActionClick", Map.of("default", Map.of(
                        "operation", "navigateLastFocusedOrOpen",
                        "url", "/?conversationId=" + conversationId))));
        try {
            return objectMapper.writeValueAsString(Map.of("notification", notification));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Nie udało się przygotować powiadomienia Web Push", exception);
        }
    }

    static String createActivityPayload(
            ObjectMapper objectMapper, String displayName, String username, UserNotification.Type type, Long postId) {
        var title = switch (type) {
            case NEW_POST -> "Nowy wpis od " + displayName;
            case NEW_COMMENT -> "Nowy komentarz od " + displayName;
            case POST_LIKED -> "Polubienie Twojego wpisu";
            case COMMENT_LIKED -> "Polubienie Twojego komentarza";
            default -> throw new IllegalArgumentException("Nieobsługiwany typ powiadomienia o aktywności");
        };
        var body = switch (type) {
            case NEW_POST -> displayName + " opublikował(a) nowy wpis.";
            case NEW_COMMENT -> displayName + " dodał(a) komentarz.";
            case POST_LIKED -> displayName + " polubił(a) Twój wpis.";
            case COMMENT_LIKED -> displayName + " polubił(a) Twój komentarz.";
            default -> throw new IllegalArgumentException("Nieobsługiwany typ powiadomienia o aktywności");
        };
        var target = type != UserNotification.Type.NEW_POST && postId != null
                ? "/?postId=" + postId
                : "/?profileUsername=" + URLEncoder.encode(username, StandardCharsets.UTF_8);
        var notification = Map.of(
                "title", title,
                "body", body,
                "icon", "/icons/icon-192x192.png",
                "badge", "/icons/icon-96x96.png",
                "data", Map.of("onActionClick", Map.of("default", Map.of(
                        "operation", "navigateLastFocusedOrOpen",
                        "url", target))));
        try {
            return objectMapper.writeValueAsString(Map.of("notification", notification));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Nie udało się przygotować powiadomienia Web Push", exception);
        }
    }

    private void send(PushSubscription subscription, String payload) {
        try {
            var endpointHost = URI.create(subscription.getEndpoint()).getHost();
            var notification = new Notification(
                    subscription.getEndpoint(),
                    subscription.getP256dhKey(),
                    subscription.getAuthKey(),
                    payload.getBytes(StandardCharsets.UTF_8),
                    TIME_TO_LIVE_SECONDS);
            sender.send(notification).whenComplete((response, error) -> {
                if (error != null) {
                    logger.warn("Web Push delivery failed for subscription {}", subscription.getId(), error);
                    return;
                }
                var status = response.getStatusCode();
                var responseBody = response.getResponseBody();
                if (responseBody != null) {
                    responseBody = responseBody.replace('\r', ' ').replace('\n', ' ');
                } else {
                    responseBody = "";
                }
                if (status == 404 || status == 410) {
                    logger.warn("Web Push endpoint {} expired subscription {} with HTTP {} (response body: {})",
                            endpointHost, subscription.getId(), status, responseBody);
                    subscriptions.deleteById(subscription.getId());
                } else if (status < 200 || status >= 300) {
                    logger.warn("Web Push endpoint {} returned HTTP {} for subscription {} (response body: {})",
                            endpointHost, status, subscription.getId(), responseBody);
                } else {
                    logger.info("Web Push endpoint {} accepted notification for subscription {} with HTTP {} (response body: {})",
                            endpointHost, subscription.getId(), status, responseBody);
                }
            });
        } catch (GeneralSecurityException | IOException | JoseException | IllegalArgumentException exception) {
            logger.warn("Could not send Web Push notification for subscription {}", subscription.getId(), exception);
        }
    }

    private record NewMessageDelivery(
            Long recipientId, String senderDisplayName, String messagePreview, Long conversationId) {
    }

    private record ActivityDelivery(
            Long recipientId, String displayName, String username, UserNotification.Type type, Long postId) {
    }
}
