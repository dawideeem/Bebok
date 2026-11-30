package com.socialapp.notifications;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebPushServiceTest {
    @Test
    void acceptsPublicVapidSubjects() {
        assertDoesNotThrow(() -> WebPushService.validateVapidSubject("mailto:push@bebok.com"));
        assertDoesNotThrow(() -> WebPushService.validateVapidSubject("https://bebok.com/contact"));
    }

    @Test
    void rejectsMissingOrLocalVapidSubjects() {
        assertThrows(IllegalStateException.class, () -> WebPushService.validateVapidSubject(""));
        assertThrows(IllegalStateException.class,
                () -> WebPushService.validateVapidSubject("mailto:admin@localhost"));
        assertThrows(IllegalStateException.class,
                () -> WebPushService.validateVapidSubject("mailto:admin@bebok.local"));
        assertThrows(IllegalStateException.class,
                () -> WebPushService.validateVapidSubject("http://bebok.com"));
    }

    @Test
    void notificationClickNavigatesToTheConversationInTheExistingApp() throws Exception {
        var objectMapper = new ObjectMapper();
        var notification = objectMapper.readTree(
                WebPushService.createPayload(objectMapper, "Bea", "Do zobaczenia!", 42L)).path("notification");

        assertEquals("Wiadomość od Bea", notification.path("title").asText());
        assertEquals("Do zobaczenia!", notification.path("body").asText());
        assertEquals(
                "navigateLastFocusedOrOpen",
                notification.path("data").path("onActionClick").path("default").path("operation").asText());
        assertEquals(
                "/?conversationId=42",
                notification.path("data").path("onActionClick").path("default").path("url").asText());
    }

    @Test
    void activityNotificationClickNavigatesToTheFollowedProfile() throws Exception {
        var objectMapper = new ObjectMapper();
        var notification = objectMapper.readTree(WebPushService.createActivityPayload(
                        objectMapper, "Bea", "bea", UserNotification.Type.NEW_POST, null))
                .path("notification");

        assertEquals("Nowy wpis od Bea", notification.path("title").asText());
        assertEquals("Bea opublikował(a) nowy wpis.", notification.path("body").asText());
        assertEquals(
                "/?profileUsername=bea",
                notification.path("data").path("onActionClick").path("default").path("url").asText());
    }

    @Test
    void commentNotificationClickNavigatesToTheCommentedPost() throws Exception {
        var objectMapper = new ObjectMapper();
        var notification = objectMapper.readTree(WebPushService.createActivityPayload(
                        objectMapper, "Bea", "bea", UserNotification.Type.NEW_COMMENT, 42L))
                .path("notification");
        assertEquals("/?postId=42",
                notification.path("data").path("onActionClick").path("default").path("url").asText());
    }

    @Test
    void likeNotificationsDescribeTheLikeAndNavigateToThePost() throws Exception {
        var objectMapper = new ObjectMapper();
        var post = objectMapper.readTree(WebPushService.createActivityPayload(
                objectMapper, "Bea", "bea", UserNotification.Type.POST_LIKED, 42L)).path("notification");
        var comment = objectMapper.readTree(WebPushService.createActivityPayload(
                objectMapper, "Bea", "bea", UserNotification.Type.COMMENT_LIKED, 42L)).path("notification");
        assertEquals("Bea polubił(a) Twój wpis.", post.path("body").asText());
        assertEquals("Bea polubił(a) Twój komentarz.", comment.path("body").asText());
        for (var notification : java.util.List.of(post, comment)) {
            assertEquals("/?postId=42",
                    notification.path("data").path("onActionClick").path("default").path("url").asText());
        }
    }
}
