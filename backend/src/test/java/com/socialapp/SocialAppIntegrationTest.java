package com.socialapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.socialapp.auth.JwtAuthenticationFilter;
import com.socialapp.chat.ChatAudioStorageService;
import com.socialapp.chat.ChatService;
import com.socialapp.chat.ChatMessage;
import com.socialapp.chat.ChatMessageRepository;
import com.socialapp.chat.ChatMessageReadReceipt;
import com.socialapp.chat.ChatMessageReadReceiptRepository;
import com.socialapp.chat.Conversation;
import com.socialapp.chat.ConversationRepository;
import com.socialapp.chat.SendMessageRequest;
import com.socialapp.friends.Friendship;
import com.socialapp.friends.FriendshipRepository;
import com.socialapp.notifications.PushSubscriptionRepository;
import com.socialapp.notifications.UserNotification;
import com.socialapp.post.PostCommentLikeRepository;
import com.socialapp.post.PostCommentRepository;
import com.socialapp.post.PostLikeRepository;
import com.socialapp.user.UserRepository;
import com.socialapp.user.UserRole;
import com.socialapp.user.UserAccount;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.util.UUID;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.time.Instant;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:bebok-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.push.vapid.public-key=",
        "app.push.vapid.private-key=",
        "app.push.vapid.subject="
})
@Transactional
class SocialAppIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ChatMessageRepository chatMessages;

    @Autowired
    private ChatMessageReadReceiptRepository chatMessageReadReceipts;

    @Autowired
    private ChatService chats;

    @Autowired
    private ChatAudioStorageService chatAudioStorage;

    @Autowired
    private ConversationRepository conversations;

    @Autowired
    private PushSubscriptionRepository pushSubscriptions;

    @Autowired
    private PostLikeRepository postLikes;

    @Autowired
    private PostCommentRepository postComments;

    @Autowired
    private PostCommentLikeRepository postCommentLikes;

    @Autowired
    private UserRepository users;

    @Autowired
    private FriendshipRepository friendships;

    @Autowired
    private EntityManager entityManager;

    @Test
    void allowsErrorDispatchWithoutExposingErrorEndpoint() throws Exception {
        mockMvc.perform(get("/error")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/error")
                        .with(request -> {
                            request.setDispatcherType(DispatcherType.ERROR);
                            return request;
                        })
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void registersProfilesFriendsAndFriendOnlyConversations() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var alice = register("alice_" + suffix);
        var bob = register("bob_" + suffix);
        var carol = register("carol_" + suffix);

        var initialSuggestions = mockMvc.perform(get("/api/users/suggestions").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, read(initialSuggestions).size());

        var profile = objectMapper.createObjectNode()
                .put("displayName", "Alicja")
                .put("bio", "Lubię góry");
        mockMutation(HttpMethod.PUT, "/api/profile", alice, profile.toString())
                .andExpect(status().isOk());
        var status = objectMapper.createObjectNode()
                .put("availability", "INVISIBLE")
                .put("customStatus", "Nie przeszkadzać");
        mockMutation(HttpMethod.PATCH, "/api/profile/status", alice, status.toString())
                .andExpect(status().isOk());
        var ownProfile = mockMvc.perform(get("/api/profile").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("Alicja", read(ownProfile).get("displayName").asText());
        assertEquals("INVISIBLE", read(ownProfile).get("availability").asText());
        assertEquals("Nie przeszkadzać", read(ownProfile).get("customStatus").asText());

        var friendView = mockMvc.perform(get("/api/users/alice_" + suffix).cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("OFFLINE", read(friendView).get("availability").asText());

        var tooLongStatus = objectMapper.createObjectNode()
                .put("availability", "AFK")
                .put("customStatus", "x".repeat(31));
        mockMutation(HttpMethod.PATCH, "/api/profile/status", alice, tooLongStatus.toString())
                .andExpect(status().isBadRequest());

        var aliceId = users.findByUsernameIgnoreCase("alice_" + suffix).orElseThrow().getId();
        var bobId = users.findByUsernameIgnoreCase("bob_" + suffix).orElseThrow().getId();
        mockMutation(HttpMethod.PUT, "/api/users/" + bobId + "/follow", alice, "{}")
                .andExpect(status().isOk());
        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/BOB_" + suffix, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var requestId = read(invitation).get("id").asLong();
        assertEquals("OUTGOING", read(invitation).get("direction").asText());
        var bobNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andReturn();
        var friendRequestNotification = StreamSupport.stream(read(bobNotifications).spliterator(), false)
                .filter(item -> "FRIEND_REQUEST".equals(item.get("type").asText()))
                .findFirst().orElseThrow();
        assertEquals("alice_" + suffix, friendRequestNotification.get("user").get("username").asText());
        assertEquals(requestId, friendRequestNotification.get("friendRequestId").asLong());

        mockMutation(HttpMethod.POST, "/api/friend-requests/" + requestId + "/accept", bob, "{}")
                .andExpect(status().isOk());
        assertTrue(read(mockMvc.perform(get("/api/users/" + bobId + "/follow").cookie(sessionCookie(alice)))
                .andExpect(status().isOk()).andReturn()).get("following").asBoolean());
        assertTrue(read(mockMvc.perform(get("/api/users/" + aliceId + "/follow").cookie(sessionCookie(bob)))
                .andExpect(status().isOk()).andReturn()).get("following").asBoolean());
        mockMutation(HttpMethod.DELETE, "/api/users/" + bobId + "/follow", alice, "")
                .andExpect(status().isOk());
        assertTrue(!read(mockMvc.perform(get("/api/users/" + bobId + "/follow").cookie(sessionCookie(alice)))
                .andExpect(status().isOk()).andReturn()).get("following").asBoolean());
        assertTrue(read(mockMvc.perform(get("/api/users/" + aliceId + "/follow").cookie(sessionCookie(bob)))
                .andExpect(status().isOk()).andReturn()).get("following").asBoolean());
        assertTrue(read(mockMutation(HttpMethod.PUT, "/api/users/" + bobId + "/follow", alice, "{}")
                .andExpect(status().isOk()).andReturn()).get("following").asBoolean());
        var updatedSuggestions = mockMvc.perform(get("/api/users/suggestions").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(updatedSuggestions).size());
        assertEquals("carol_" + suffix, read(updatedSuggestions).get(0).get("username").asText());
        var friendList = mockMvc.perform(get("/api/friends").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(friendList).size());

        var conversation = mockMutation(HttpMethod.POST, "/api/chats/BOB_" + suffix, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var conversationId = read(conversation).get("id").asLong();
        mockMvc.perform(get("/api/chats/" + conversationId + "/messages").cookie(sessionCookie(bob)))
                .andExpect(status().isOk());
        mockMutation(HttpMethod.POST, "/api/chats/alice_" + suffix, carol, "{}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void groupCardsBlockAllMessageTypesAndRejectOutsiders() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceName = "cards_a_" + suffix;
        var bobName = "cards_b_" + suffix;
        var carolName = "cards_c_" + suffix;
        var daveName = "cards_d_" + suffix;
        var outsiderName = "cards_o_" + suffix;
        var alice = register(aliceName);
        var bob = register(bobName);
        var carol = register(carolName);
        var dave = register(daveName);
        var outsider = register(outsiderName);
        var aliceUser = users.findByUsernameIgnoreCase(aliceName).orElseThrow();
        var bobUser = users.findByUsernameIgnoreCase(bobName).orElseThrow();
        var carolUser = users.findByUsernameIgnoreCase(carolName).orElseThrow();
        var daveUser = users.findByUsernameIgnoreCase(daveName).orElseThrow();
        var group = conversations.save(new Conversation(
                aliceUser, Set.of(aliceUser, bobUser, carolUser, daveUser), "Kartki"));
        var cardsPath = "/api/chats/" + group.getId() + "/cards";
        var proposalsPath = "/api/chats/" + group.getId() + "/settings/proposals";
        var body = objectMapper.createObjectNode().put("type", "YELLOW_CARD")
                .put("targetUserId", bobUser.getId()).put("value", "Żółta kartka").toString();
        mockMutation(HttpMethod.POST, proposalsPath, outsider, body)
                .andExpect(status().isBadRequest());
        var selfBody = objectMapper.createObjectNode().put("type", "YELLOW_CARD")
                .put("targetUserId", aliceUser.getId()).toString();
        mockMutation(HttpMethod.POST, proposalsPath, alice, selfBody)
                .andExpect(status().isBadRequest());
        mockMutation(HttpMethod.POST, cardsPath + "/" + bobUser.getId(), alice, "{}")
                .andExpect(status().is4xxClientError());
        var proposal = mockMutation(HttpMethod.POST, proposalsPath, alice, body)
                .andExpect(status().isOk()).andReturn();
        var votePath = proposalsPath + "/" + read(proposal).get("id").asLong() + "/vote";
        mockMutation(HttpMethod.POST, proposalsPath, alice, body).andExpect(status().isBadRequest());
        mockMutation(HttpMethod.POST, votePath, alice, "{\"approved\":true}")
                .andExpect(status().isBadRequest());
        mockMutation(HttpMethod.POST, votePath, bob, "{\"approved\":false}")
                .andExpect(status().isOk());
        mockMutation(HttpMethod.POST, votePath, bob, "{\"approved\":true}")
                .andExpect(status().isBadRequest());
        mockMutation(HttpMethod.POST, votePath, carol, "{\"approved\":true}")
                .andExpect(status().isOk());
        var before = mockMvc.perform(get(cardsPath).cookie(sessionCookie(alice)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(0, StreamSupport.stream(read(before).spliterator(), false)
                .filter(card -> card.get("userId").asLong() == bobUser.getId())
                .findFirst().orElseThrow().get("yellowCards").asInt());
        mockMutation(HttpMethod.POST, votePath, dave, "{\"approved\":true}")
                .andExpect(status().isOk());
        mockMutation(HttpMethod.POST, votePath, dave, "{\"approved\":true}")
                .andExpect(status().isBadRequest());
        var after = mockMvc.perform(get(cardsPath).cookie(sessionCookie(alice)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(1, StreamSupport.stream(read(after).spliterator(), false)
                .filter(card -> card.get("userId").asLong() == bobUser.getId())
                .findFirst().orElseThrow().get("yellowCards").asInt());
        mockMutation(HttpMethod.POST, proposalsPath, alice, body).andExpect(status().isBadRequest());
        assertThrows(IllegalArgumentException.class,
                () -> chats.send(new SendMessageRequest(group.getId(), "Tekst"), bobUser));
        var image = new MockMultipartFile("image", "test.png", "image/png", new byte[] {1});
        assertThrows(IllegalArgumentException.class, () -> chats.sendImage(group.getId(), "", image, bobUser));
        var audio = new MockMultipartFile("audio", "test.webm", "audio/webm", new byte[] {1});
        assertThrows(IllegalArgumentException.class, () -> chats.sendAudio(group.getId(), audio, bobUser));
        assertTrue(chatMessages.findByConversation(group).isEmpty());
    }

    @Test
    void searchesMessageHistoryAndPhotosWithoutExposingScratchesOrOtherConversations() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceName = "search_a_" + suffix;
        var bobName = "search_b_" + suffix;
        var carolName = "search_c_" + suffix;
        var outsiderName = "search_d_" + suffix;
        register(aliceName);
        var bobSession = register(bobName);
        register(carolName);
        var outsiderSession = register(outsiderName);
        var alice = users.findByUsernameIgnoreCase(aliceName).orElseThrow();
        var bob = users.findByUsernameIgnoreCase(bobName).orElseThrow();
        var carol = users.findByUsernameIgnoreCase(carolName).orElseThrow();
        var group = conversations.save(new Conversation(alice, Set.of(alice, bob, carol), "Search"));
        var other = conversations.save(new Conversation(alice, Set.of(alice, bob, carol), "Other"));
        for (int i = 0; i < 22; i++) {
            chatMessages.save(new ChatMessage(group, alice, "Wakacje " + i));
        }
        var photo = chatMessages.save(new ChatMessage(group, alice, "WAKACJE 100%_test", "photo.png"));
        chatMessages.save(new ChatMessage(group, alice, "Wakacje sekret", "secret.png", null, true, true));
        chatMessages.save(new ChatMessage(other, alice, "Wakacje obca rozmowa"));
        var anonymous = chatMessages.save(new ChatMessage(group, alice, "Wakacje anonim", null, null, true, false));
        chatMessages.flush();

        var first = chats.search(group.getId(), "wakacje", false, null, bob);
        assertEquals(20, first.messages().size());
        assertTrue(first.hasMore());
        assertEquals(anonymous.getId(), first.messages().get(0).id());
        assertEquals(null, first.messages().get(0).senderUsername());
        var second = chats.search(group.getId(), "wakacje", false, first.messages().getLast().id(), bob);
        assertEquals(4, second.messages().size());
        assertFalse(second.hasMore());
        var photos = chats.search(group.getId(), "", true, null, bob);
        assertEquals(1, photos.messages().size());
        assertEquals(photo.getId(), photos.messages().get(0).id());
        assertEquals(photo.getId(), chats.search(group.getId(), "100%_", false, null, bob).messages().get(0).id());
        assertTrue(chats.search(group.getId(), "sekret", false, null, bob).messages().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> chats.search(group.getId(), " ", false, null, bob));
        var response = mockMvc.perform(get("/api/chats/" + group.getId() + "/messages/search")
                        .param("search", "wakacje").cookie(sessionCookie(bobSession)))
                .andExpect(status().isOk()).andReturn();
        assertTrue(read(response).get("hasMore").asBoolean());
        assertEquals(20, read(response).get("messages").size());
        assertTrue(read(response).get("messages").get(0).get("senderUsername").isNull());
        mockMvc.perform(get("/api/chats/" + group.getId() + "/messages/search")
                        .param("photosOnly", "true").cookie(sessionCookie(outsiderSession)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void repliesPreservePrivacyAndRejectMessagesFromOtherConversations() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceName = "reply_a_" + suffix;
        var bobName = "reply_b_" + suffix;
        var carolName = "reply_c_" + suffix;
        register(aliceName);
        register(bobName);
        register(carolName);
        var alice = users.findByUsernameIgnoreCase(aliceName).orElseThrow();
        var bob = users.findByUsernameIgnoreCase(bobName).orElseThrow();
        var carol = users.findByUsernameIgnoreCase(carolName).orElseThrow();
        var group = conversations.save(new Conversation(alice, Set.of(alice, bob, carol), "Replies"));
        var other = conversations.save(new Conversation(alice, Set.of(alice, bob, carol), "Other"));
        var original = chatMessages.save(new ChatMessage(group, alice, "Oryginalna wiadomość"));
        var foreign = chatMessages.save(new ChatMessage(other, alice, "Inna rozmowa"));
        var secret = chatMessages.save(new ChatMessage(group, alice, "Ukryta treść",
                null, null, true, true));

        var reply = chats.send(new SendMessageRequest(group.getId(), "Odpowiedź", false, false, original.getId()), bob);
        assertEquals(original.getId(), reply.replyTo().id());
        assertEquals(aliceName, reply.replyTo().senderUsername());
        assertEquals("Oryginalna wiadomość", reply.replyTo().preview());
        var anonymousReply = chats.send(new SendMessageRequest(group.getId(), "Odpowiedź", false, false, secret.getId()), bob);
        assertEquals(null, anonymousReply.replyTo().senderUsername());
        assertEquals("Zdrapka", anonymousReply.replyTo().preview());
        assertThrows(IllegalArgumentException.class,
                () -> chats.send(new SendMessageRequest(group.getId(), "Nie", false, false, foreign.getId()), bob));
        assertEquals(original.getId(), chats.history(group.getId(), null, bob).messages().stream()
                .filter(message -> message.id().equals(reply.id())).findFirst().orElseThrow().replyTo().id());

        chatMessages.findByReplyTo_IdIn(List.of(original.getId())).forEach(message -> message.setReplyTo(null));
        chatMessages.delete(original);
        entityManager.flush();
        entityManager.clear();
        assertEquals(null, chatMessages.findById(reply.id()).orElseThrow().getReplyTo());
    }

    @Test
    void createsGroupChatsSendsMessagesAndRestrictsAccessToParticipants() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceUsername = "group_alice_" + suffix;
        var bobUsername = "group_bob_" + suffix;
        var carolUsername = "group_carol_" + suffix;
        var outsiderUsername = "group_outsider_" + suffix;
        var alice = register(aliceUsername);
        var bob = register(bobUsername);
        var carol = register(carolUsername);
        var outsider = register(outsiderUsername);

        for (var friend : new String[][] {{bobUsername, bob}, {carolUsername, carol}}) {
            var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/" + friend[0], alice, "{}")
                    .andExpect(status().isOk())
                    .andReturn();
            mockMutation(HttpMethod.POST,
                    "/api/friend-requests/" + read(invitation).get("id").asLong() + "/accept", friend[1], "{}")
                    .andExpect(status().isOk());
        }

        var groupRequest = objectMapper.createObjectNode();
        groupRequest.put("name", "Weekend");
        var bobId = users.findByUsernameIgnoreCase(bobUsername).orElseThrow().getId();
        var carolId = users.findByUsernameIgnoreCase(carolUsername).orElseThrow().getId();
        groupRequest.putArray("memberIds").add(bobId).add(carolId);
        var created = mockMutation(HttpMethod.POST, "/api/chats/groups", alice, groupRequest.toString())
                .andExpect(status().isOk())
                .andReturn();
        var conversationId = read(created).get("id").asLong();
        assertTrue(read(created).get("group").asBoolean());
        assertEquals(3, read(created).get("participants").size());
        assertEquals("Weekend", read(created).get("name").asText());

        var secondGroup = mockMutation(HttpMethod.POST, "/api/chats/groups", alice, groupRequest.toString())
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(read(secondGroup).get("id").asLong() != conversationId);

        var aliceAccount = users.findByUsernameIgnoreCase(aliceUsername).orElseThrow();
        var bobAccount = users.findByUsernameIgnoreCase(bobUsername).orElseThrow();
        var aliceMessage = chats.send(new SendMessageRequest(conversationId, "Cześć wszystkim!"), aliceAccount);
        var legacyNotification = new UserNotification(bobAccount, aliceAccount, UserNotification.Type.NEW_MESSAGE,
                null, conversationId, "Starsze powiadomienie");
        var otherNotification = new UserNotification(bobAccount, aliceAccount, UserNotification.Type.CROWN_TRANSFERRED,
                null, conversationId, "Korona");
        entityManager.persist(legacyNotification);
        entityManager.persist(otherNotification);
        var beforeRead = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(bob)))
                .andExpect(status().isOk()).andReturn();
        assertTrue(StreamSupport.stream(read(beforeRead).spliterator(), false)
                .anyMatch(item -> "NEW_MESSAGE".equals(item.get("type").asText())
                        && item.get("messageId").asLong() == aliceMessage.id()));
        var bobHistory = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("Cześć wszystkim!", read(bobHistory).get("messages").get(0).get("content").asText());

        var bobRead = mockMutation(HttpMethod.POST, "/api/chats/" + conversationId + "/read", bob, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var bobReceipts = read(bobRead).get(0).get("readBy");
        assertEquals(1, bobReceipts.size());
        assertEquals(bobUsername, bobReceipts.get(0).get("username").asText());
        var bobAfterRead = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(bob)))
                .andExpect(status().isOk()).andReturn();
        assertTrue(StreamSupport.stream(read(bobAfterRead).spliterator(), false)
                .noneMatch(item -> "NEW_MESSAGE".equals(item.get("type").asText())
                        && item.get("messageId").asLong() == aliceMessage.id()));
        assertTrue(StreamSupport.stream(read(bobAfterRead).spliterator(), false)
                .noneMatch(item -> item.get("id").asLong() == legacyNotification.getId()));
        assertTrue(StreamSupport.stream(read(bobAfterRead).spliterator(), false)
                .anyMatch(item -> item.get("id").asLong() == otherNotification.getId()));
        var carolBeforeRead = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(carol)))
                .andExpect(status().isOk()).andReturn();
        assertTrue(StreamSupport.stream(read(carolBeforeRead).spliterator(), false)
                .anyMatch(item -> "NEW_MESSAGE".equals(item.get("type").asText())
                        && item.get("messageId").asLong() == aliceMessage.id()));
        var repeatedBobRead = mockMutation(
                HttpMethod.POST, "/api/chats/" + conversationId + "/read", bob, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(repeatedBobRead).size());

        var carolRead = mockMutation(
                HttpMethod.POST, "/api/chats/" + conversationId + "/read", carol, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var allReceipts = read(carolRead).get(0).get("readBy");
        assertEquals(2, allReceipts.size());
        assertEquals(carolUsername, allReceipts.get(1).get("username").asText());
        var aliceHistory = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, read(aliceHistory).get("messages").get(0).get("readBy").size());

        var bobMessage = chats.send(new SendMessageRequest(conversationId, "Wiadomość Boba"), bobAccount);
        var reaction = mockMutation(HttpMethod.POST,
                "/api/chats/" + conversationId + "/messages/" + bobMessage.id() + "/reactions",
                alice, objectMapper.createObjectNode().put("emoji", "❤️").toString())
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(bobUsername, read(reaction).get("crownHolderUsername").asText());
        var notifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(alice)))
                .andExpect(status().isOk()).andReturn();
        assertTrue(StreamSupport.stream(read(notifications).spliterator(), false)
                .anyMatch(notification -> "CROWN_TRANSFERRED".equals(notification.get("type").asText())));

        mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .cookie(sessionCookie(outsider)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginSetsAnHttpOnlySessionCookie() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        register("login_" + suffix);
        var requestBody = objectMapper.createObjectNode()
                .put("username", "login_" + suffix)
                .put("password", "password123");

        var response = mockMutation(HttpMethod.POST, "/api/auth/login", null, requestBody.toString())
                .andExpect(status().isOk())
                .andReturn();
        var cookieHeader = response.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith(JwtAuthenticationFilter.COOKIE_NAME + "="))
                .findFirst().orElseThrow();
        assertTrue(cookieHeader.contains("HttpOnly"));
        assertTrue(cookieHeader.contains("SameSite=Strict"));
        var session = cookieHeader.substring(JwtAuthenticationFilter.COOKIE_NAME.length() + 1,
                cookieHeader.indexOf(';'));
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(session)))
                .andExpect(status().isOk());
    }

    @Test
    void updatesAccountDetailsAndRefreshesSessionAfterUsernameChange() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var originalSession = register("account_" + suffix);
        var username = "renamed_" + suffix;
        var email = "renamed_" + suffix + "@example.test";
        var currentSettings = mockMvc.perform(get("/api/auth/account").cookie(sessionCookie(originalSession)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("account_" + suffix, read(currentSettings).get("username").asText());
        assertEquals("account_" + suffix + "@example.test", read(currentSettings).get("email").asText());
        var update = objectMapper.createObjectNode()
                .put("username", username)
                .put("email", email)
                .put("currentPassword", "password123");

        var result = mockMutation(HttpMethod.PUT, "/api/auth/account", originalSession, update.toString())
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(username, read(result).get("username").asText());
        assertEquals(email, read(result).get("email").asText());

        var updatedSessionHeader = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith(JwtAuthenticationFilter.COOKIE_NAME + "="))
                .findFirst().orElseThrow();
        var updatedSession = updatedSessionHeader.substring(
                JwtAuthenticationFilter.COOKIE_NAME.length() + 1, updatedSessionHeader.indexOf(';'));
        var profile = mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(updatedSession)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(username, read(profile).get("username").asText());
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(originalSession)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changesPasswordOnlyAfterConfirmingCurrentPassword() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var username = "password_" + suffix;
        var session = register(username);
        var invalidChange = objectMapper.createObjectNode()
                .put("currentPassword", "incorrect")
                .put("newPassword", "newPassword123");
        mockMutation(HttpMethod.PUT, "/api/auth/password", session, invalidChange.toString())
                .andExpect(status().isBadRequest());

        var passwordChange = objectMapper.createObjectNode()
                .put("currentPassword", "password123")
                .put("newPassword", "newPassword123");
        var result = mockMutation(HttpMethod.PUT, "/api/auth/password", session, passwordChange.toString())
                .andExpect(status().isOk())
                .andReturn();
        var sessionHeader = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith(JwtAuthenticationFilter.COOKIE_NAME + "="))
                .findFirst().orElseThrow();
        var updatedSession = sessionHeader.substring(
                JwtAuthenticationFilter.COOKIE_NAME.length() + 1, sessionHeader.indexOf(';'));
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(updatedSession)))
                .andExpect(status().isOk());

        var login = objectMapper.createObjectNode()
                .put("username", username)
                .put("password", "newPassword123");
        mockMutation(HttpMethod.POST, "/api/auth/login", null, login.toString())
                .andExpect(status().isOk());
    }

    @Test
    void preventsChangingAccountDetailsToIdentifiersOwnedByAnotherUser() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var existingSession = register("existing_" + suffix);
        var currentSession = register("current_" + suffix);
        var update = objectMapper.createObjectNode()
                .put("username", "existing_" + suffix)
                .put("email", "new_" + suffix + "@example.test")
                .put("currentPassword", "password123");

        mockMutation(HttpMethod.PUT, "/api/auth/account", currentSession, update.toString())
                .andExpect(status().isBadRequest());

        var emailUpdate = objectMapper.createObjectNode()
                .put("username", "renamed_" + suffix)
                .put("email", "existing_" + suffix + "@example.test")
                .put("currentPassword", "password123");
        mockMutation(HttpMethod.PUT, "/api/auth/account", currentSession, emailUpdate.toString())
                .andExpect(status().isBadRequest());
        var currentSettings = mockMvc.perform(get("/api/auth/account").cookie(sessionCookie(currentSession)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("current_" + suffix, read(currentSettings).get("username").asText());
        assertEquals("current_" + suffix + "@example.test", read(currentSettings).get("email").asText());
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(existingSession)))
                .andExpect(status().isOk());
    }

    @Test
    void usernameUniquenessMatchesWholeNameRatherThanPrefix() throws Exception {
        register("Test");
        var newUser = register("Test12345");
        var currentUser = mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(newUser)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("test12345", read(currentUser).get("username").asText());

        var duplicate = objectMapper.createObjectNode()
                .put("username", "test")
                .put("email", "duplicate-test@example.test")
                .put("password", "password123")
                .put("displayName", "Duplicate Test");
        var response = mockMutation(HttpMethod.POST, "/api/auth/register", null, duplicate.toString())
                .andExpect(status().isBadRequest())
                .andReturn();
        assertEquals("Nazwa użytkownika \"test\" jest już zajęta",
                read(response).get("message").asText());
    }

    @Test
    void notifiesExistingUsersWhenAnAccountJoinsAndAllowsMarkingNotificationRead() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var existingUser = register("existing_" + suffix);
        var newUser = register("new_user_" + suffix);

        var received = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(existingUser)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(received).size());
        var notification = read(received).get(0);
        assertEquals("NEW_USER_JOINED", notification.get("type").asText());
        assertEquals("new_user_" + suffix, notification.get("user").get("username").asText());
        assertTrue(!notification.get("read").asBoolean());

        var ownNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(newUser)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(ownNotifications).size());

        mockMutation(HttpMethod.POST, "/api/notifications/" + notification.get("id").asLong() + "/read",
                existingUser, "{}").andExpect(status().isOk());
        var updated = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(existingUser)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(updated).size());
    }

    @Test
    void followsUsersAndNotifiesFollowersAboutNewPostsAndComments() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var follower = register("follower_" + suffix);
        var followed = register("followed_" + suffix);
        var outsider = register("outsider_" + suffix);
        var followerId = users.findByUsernameIgnoreCase("follower_" + suffix).orElseThrow().getId();
        var followedId = users.findByUsernameIgnoreCase("followed_" + suffix).orElseThrow().getId();

        mockMutation(HttpMethod.DELETE, "/api/notifications", follower, "");
        mockMutation(HttpMethod.DELETE, "/api/notifications", followed, "");
        mockMutation(HttpMethod.DELETE, "/api/notifications", outsider, "");

        var following = mockMutation(
                HttpMethod.PUT, "/api/users/" + followedId + "/follow", follower, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(read(following).get("following").asBoolean());
        mockMutation(HttpMethod.PUT, "/api/users/" + followerId + "/follow", follower, "{}")
                .andExpect(status().isBadRequest());

        var createdPost = mockMultipartMutation(
                HttpMethod.POST,
                "/api/posts",
                followed,
                Map.of("content", "Nowy wpis obserwowanej osoby"),
                new MockMultipartFile[0])
                .andExpect(status().isOk())
                .andReturn();
        var postId = read(createdPost).get("id").asLong();

        var postNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(follower)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(postNotifications).size());
        assertEquals("NEW_POST", read(postNotifications).get(0).get("type").asText());
        assertEquals("followed_" + suffix,
                read(postNotifications).get(0).get("user").get("username").asText());
        var outsiderNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(outsider)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(outsiderNotifications).size());

        var commentBody = objectMapper.createObjectNode().put("content", "Komentarz obserwowanej osoby");
        mockMutation(
                HttpMethod.POST, "/api/posts/" + postId + "/comments", followed, commentBody.toString())
                .andExpect(status().isOk());
        var activityNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(follower)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, read(activityNotifications).size());
        assertEquals("NEW_COMMENT", read(activityNotifications).get(0).get("type").asText());
        assertEquals(postId, read(activityNotifications).get(0).get("postId").asLong());
        var fetchedPost = mockMvc.perform(get("/api/posts/" + postId).cookie(sessionCookie(followed)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(postId, read(fetchedPost).get("id").asLong());
        mockMvc.perform(get("/api/posts/" + postId).cookie(sessionCookie(outsider)))
                .andExpect(status().isBadRequest());

        var unfollowed = mockMutation(
                HttpMethod.DELETE, "/api/users/" + followedId + "/follow", follower, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(!read(unfollowed).get("following").asBoolean());
        mockMutation(HttpMethod.DELETE, "/api/notifications", follower, "");
        mockMultipartMutation(
                HttpMethod.POST,
                "/api/posts",
                followed,
                Map.of("content", "Wpis po zaprzestaniu obserwowania"),
                new MockMultipartFile[0])
                .andExpect(status().isOk());
        var noNewNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(follower)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(noNewNotifications).size());
    }

    @Test
    void commentNotificationPointsToThePostRatherThanTheCommenter() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var owner = register("owner_" + suffix);
        var commenter = register("commenter_" + suffix);
        var invitation = mockMutation(
                HttpMethod.POST, "/api/friend-requests/commenter_" + suffix, owner, "{}")
                .andExpect(status().isOk()).andReturn();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + read(invitation).get("id").asLong()
                + "/accept", commenter, "{}").andExpect(status().isOk());
        mockMutation(HttpMethod.DELETE, "/api/notifications", owner, "").andExpect(status().isNoContent());

        var created = mockMultipartMutation(HttpMethod.POST, "/api/posts", owner,
                Map.of("content", "Wpis właściciela"), new MockMultipartFile[0])
                .andExpect(status().isOk()).andReturn();
        var postId = read(created).get("id").asLong();
        mockMutation(HttpMethod.POST, "/api/posts/" + postId + "/comments", commenter,
                objectMapper.createObjectNode().put("content", "Komentarz znajomego").toString())
                .andExpect(status().isOk());

        var response = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(owner)))
                .andExpect(status().isOk()).andReturn();
        assertEquals("NEW_COMMENT", read(response).get(0).get("type").asText());
        assertEquals(postId, read(response).get(0).get("postId").asLong());
        assertEquals("commenter_" + suffix, read(response).get(0).get("user").get("username").asText());
        mockMvc.perform(get("/api/posts/" + postId).cookie(sessionCookie(owner)))
                .andExpect(status().isOk());
    }

    @Test
    void notifiesAuthorsOnceForEachNewLikeAndNotForTheirOwnLikes() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var owner = register("like_owner_" + suffix);
        var liker = register("like_friend_" + suffix);
        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/like_friend_" + suffix, owner, "{}")
                .andExpect(status().isOk()).andReturn();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + read(invitation).get("id").asLong()
                + "/accept", liker, "{}").andExpect(status().isOk());

        var created = mockMultipartMutation(HttpMethod.POST, "/api/posts", owner,
                Map.of("content", "Wpis"), new MockMultipartFile[0]).andExpect(status().isOk()).andReturn();
        var postId = read(created).get("id").asLong();
        var comment = mockMutation(HttpMethod.POST, "/api/posts/" + postId + "/comments", liker,
                objectMapper.createObjectNode().put("content", "Komentarz").toString())
                .andExpect(status().isOk()).andReturn();
        var commentId = read(comment).get("id").asLong();
        var likerId = users.findByUsernameIgnoreCase("like_friend_" + suffix).orElseThrow().getId();
        var ownerId = users.findByUsernameIgnoreCase("like_owner_" + suffix).orElseThrow().getId();
        mockMutation(HttpMethod.DELETE, "/api/users/" + likerId + "/follow", owner, "{}")
                .andExpect(status().isOk());
        mockMutation(HttpMethod.DELETE, "/api/users/" + ownerId + "/follow", liker, "{}")
                .andExpect(status().isOk());
        mockMutation(HttpMethod.DELETE, "/api/notifications", owner, "").andExpect(status().isNoContent());
        mockMutation(HttpMethod.DELETE, "/api/notifications", liker, "").andExpect(status().isNoContent());

        var postLikeUrl = "/api/posts/" + postId + "/like";
        var commentLikeUrl = "/api/posts/" + postId + "/comments/" + commentId + "/like";
        mockMutation(HttpMethod.PUT, postLikeUrl, liker, "{}").andExpect(status().isOk());
        mockMutation(HttpMethod.PUT, postLikeUrl, liker, "{}").andExpect(status().isOk());
        mockMutation(HttpMethod.PUT, postLikeUrl, owner, "{}").andExpect(status().isOk());
        var postNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(owner)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(1, read(postNotifications).size());
        assertEquals("POST_LIKED", read(postNotifications).get(0).get("type").asText());
        assertEquals(postId, read(postNotifications).get(0).get("postId").asLong());
        assertEquals("like_friend_" + suffix, read(postNotifications).get(0).get("user").get("username").asText());

        mockMutation(HttpMethod.PUT, commentLikeUrl, owner, "{}").andExpect(status().isOk());
        mockMutation(HttpMethod.PUT, commentLikeUrl, owner, "{}").andExpect(status().isOk());
        mockMutation(HttpMethod.PUT, commentLikeUrl, liker, "{}").andExpect(status().isOk());
        var commentNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(liker)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(1, read(commentNotifications).size());
        assertEquals("COMMENT_LIKED", read(commentNotifications).get(0).get("type").asText());
        assertEquals(postId, read(commentNotifications).get(0).get("postId").asLong());
        assertEquals("like_owner_" + suffix, read(commentNotifications).get(0).get("user").get("username").asText());

        mockMutation(HttpMethod.DELETE, commentLikeUrl, owner, "").andExpect(status().isOk());
        mockMutation(HttpMethod.PUT, commentLikeUrl, owner, "{}").andExpect(status().isOk());
        var afterRelike = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(liker)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(2, read(afterRelike).size());
    }

    @Test
    void clearsNotificationsOnlyForTheAuthenticatedUser() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var firstUser = register("first_" + suffix);
        var secondUser = register("second_" + suffix);
        register("third_" + suffix);

        var firstNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(firstUser)))
                .andExpect(status().isOk())
                .andReturn();
        var secondNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(secondUser)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, read(firstNotifications).size());
        assertEquals(1, read(secondNotifications).size());

        mockMutation(HttpMethod.DELETE, "/api/notifications", firstUser, "")
                .andExpect(status().isNoContent());

        var cleared = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(firstUser)))
                .andExpect(status().isOk())
                .andReturn();
        var otherUserNotifications = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(secondUser)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(cleared).size());
        assertEquals(1, read(otherUserNotifications).size());
    }

    @Test
    void storesPushSubscriptionsForTheirAuthenticatedOwnerOnly() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var firstUser = register("push_first_" + suffix);
        var secondUser = register("push_second_" + suffix);
        var endpoint = "https://fcm.googleapis.com/fcm/send/" + suffix;
        var subscription = objectMapper.createObjectNode()
                .put("endpoint", endpoint)
                .set("keys", objectMapper.createObjectNode()
                        .put("p256dh", "AQIDBA")
                        .put("auth", "BQYHCA"));
        var body = objectMapper.writeValueAsString(subscription);

        mockMutation(HttpMethod.PUT, "/api/push/subscriptions", firstUser, body)
                .andExpect(status().isNoContent());
        mockMutation(HttpMethod.PUT, "/api/push/subscriptions", secondUser, body)
                .andExpect(status().isNoContent());
        assertEquals(1, pushSubscriptions.count());
        assertEquals("push_second_" + suffix,
                pushSubscriptions.findByEndpoint(endpoint).orElseThrow().getUser().getUsername());

        var deleteBody = objectMapper.createObjectNode().put("endpoint", endpoint).toString();
        mockMutation(HttpMethod.DELETE, "/api/push/subscriptions/current", firstUser, deleteBody)
                .andExpect(status().isNoContent());
        assertEquals(1, pushSubscriptions.count());

        mockMutation(HttpMethod.DELETE, "/api/push/subscriptions/current", secondUser, deleteBody)
                .andExpect(status().isNoContent());
        assertEquals(0, pushSubscriptions.count());

        var invalidEndpoint = objectMapper.createObjectNode()
                .put("endpoint", "http://127.0.0.1/internal")
                .set("keys", objectMapper.createObjectNode()
                        .put("p256dh", "AQIDBA")
                        .put("auth", "BQYHCA"));
        mockMutation(HttpMethod.PUT, "/api/push/subscriptions", firstUser,
                objectMapper.writeValueAsString(invalidEndpoint))
                .andExpect(status().isBadRequest());

        var appleEndpoint = "https://web.push.apple.com/" + suffix;
        var appleSubscription = objectMapper.createObjectNode()
                .put("endpoint", appleEndpoint)
                .set("keys", objectMapper.createObjectNode()
                        .put("p256dh", "AQIDBA")
                        .put("auth", "BQYHCA"));
        mockMutation(HttpMethod.PUT, "/api/push/subscriptions", firstUser,
                objectMapper.writeValueAsString(appleSubscription))
                .andExpect(status().isNoContent());
        assertEquals(appleEndpoint, pushSubscriptions.findByEndpoint(appleEndpoint)
                .orElseThrow().getEndpoint());

        var wrongAppleHost = objectMapper.createObjectNode()
                .put("endpoint", "https://apple.com/" + suffix)
                .set("keys", objectMapper.createObjectNode()
                        .put("p256dh", "AQIDBA")
                        .put("auth", "BQYHCA"));
        mockMutation(HttpMethod.PUT, "/api/push/subscriptions", firstUser,
                objectMapper.writeValueAsString(wrongAppleHost))
                .andExpect(status().isBadRequest());
    }

    @Test
    void storesAndTogglesChatReactionsForConversationParticipants() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceUsername = "reaction_alice_" + suffix;
        var bobUsername = "reaction_bob_" + suffix;
        var alice = register(aliceUsername);
        var bob = register(bobUsername);

        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var invitationId = read(invitation).get("id").asLong();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + invitationId + "/accept", bob, "{}")
                .andExpect(status().isOk());

        var opened = mockMutation(HttpMethod.POST, "/api/chats/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var conversationId = read(opened).get("id").asLong();
        var conversation = conversations.findById(conversationId).orElseThrow();
        var sender = users.findByUsernameIgnoreCase(aliceUsername).orElseThrow();
        var message = chatMessages.save(new ChatMessage(conversation, sender, "Hello!"));
        var reactionUrl = "/api/chats/" + conversationId + "/messages/" + message.getId() + "/reactions";
        var reactionBody = objectMapper.createObjectNode().put("emoji", "❤️").toString();

        var aliceReaction = mockMutation(HttpMethod.POST, reactionUrl, alice, reactionBody)
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(aliceReaction).get("reactions").get(0).get("usernames").size());
        assertEquals(aliceUsername,
                read(aliceReaction).get("reactions").get(0).get("usernames").get(0).asText());

        var bobReaction = mockMutation(HttpMethod.POST, reactionUrl, bob, reactionBody)
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, read(bobReaction).get("reactions").get(0).get("usernames").size());

        var bobRemovedReaction = mockMutation(HttpMethod.POST, reactionUrl, bob, reactionBody)
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(bobRemovedReaction).get("reactions").get(0).get("usernames").size());

        var history = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("❤️", read(history).get("messages").get(0).get("reactions").get(0).get("emoji").asText());

        var surprisedReaction = objectMapper.createObjectNode().put("emoji", "😮").toString();
        var bobSurprisedReaction = mockMutation(
                HttpMethod.POST, reactionUrl, bob, surprisedReaction)
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(read(bobSurprisedReaction).get("reactions")
                .findValuesAsText("emoji").contains("😮"));

        var unsupportedReaction = objectMapper.createObjectNode().put("emoji", "🔥").toString();
        mockMutation(HttpMethod.POST, reactionUrl, alice, unsupportedReaction)
                .andExpect(status().isBadRequest());
    }

    @Test
    void marksIncomingMessagesDisplayedForTheConversationReader() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceUsername = "read_alice_" + suffix;
        var bobUsername = "read_bob_" + suffix;
        var alice = register(aliceUsername);
        var bob = register(bobUsername);

        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var requestId = read(invitation).get("id").asLong();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + requestId + "/accept", bob, "{}")
                .andExpect(status().isOk());
        var opened = mockMutation(HttpMethod.POST, "/api/chats/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var conversationId = read(opened).get("id").asLong();
        var conversation = conversations.findById(conversationId).orElseThrow();
        var aliceAccount = users.findByUsernameIgnoreCase(aliceUsername).orElseThrow();
        var bobAccount = users.findByUsernameIgnoreCase(bobUsername).orElseThrow();
        var fromAlice = chatMessages.save(new ChatMessage(conversation, aliceAccount, "Cześć"));
        var fromBob = chatMessages.save(new ChatMessage(conversation, bobAccount, "Hej"));

        var bobRead = mockMutation(HttpMethod.POST, "/api/chats/" + conversationId + "/read", bob, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(bobRead).size());
        assertEquals(aliceUsername, read(bobRead).get(0).get("senderUsername").asText());
        assertTrue(!read(bobRead).get(0).get("displayedAt").isNull());

        var aliceHistory = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var aliceMessages = read(aliceHistory).get("messages");
        var aliceMessageView = StreamSupport.stream(aliceMessages.spliterator(), false)
                .filter(item -> item.get("id").asLong() == fromAlice.getId())
                .findFirst().orElseThrow();
        var bobMessageView = StreamSupport.stream(aliceMessages.spliterator(), false)
                .filter(item -> item.get("id").asLong() == fromBob.getId())
                .findFirst().orElseThrow();
        assertTrue(!aliceMessageView.get("displayedAt").isNull());
        assertTrue(bobMessageView.get("displayedAt").isNull());

        var aliceRead = mockMutation(HttpMethod.POST, "/api/chats/" + conversationId + "/read", alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(bobUsername, read(aliceRead).get(0).get("senderUsername").asText());
    }

    @Test
    void uploadsAndPlaysVoiceMessagesOnlyForConversationParticipants() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceUsername = "voice_alice_" + suffix;
        var bobUsername = "voice_bob_" + suffix;
        var outsiderUsername = "voice_outsider_" + suffix;
        var alice = register(aliceUsername);
        var bob = register(bobUsername);
        var outsider = register(outsiderUsername);

        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var requestId = read(invitation).get("id").asLong();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + requestId + "/accept", bob, "{}")
                .andExpect(status().isOk());
        var opened = mockMutation(HttpMethod.POST, "/api/chats/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var conversationId = read(opened).get("id").asLong();
        var audioBytes = new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3, 0x01, 0x02};
        var voice = new MockMultipartFile("audio", "voice.webm", "audio/webm;codecs=opus", audioBytes);

        var uploaded = mockMultipartMutation(
                HttpMethod.POST, "/api/chats/" + conversationId + "/messages/audio",
                alice, Map.of(), voice)
                .andExpect(status().isOk())
                .andReturn();
        var voiceMessage = read(uploaded);
        var messageId = voiceMessage.get("id").asLong();
        var audioPath = chatMessages.findById(messageId).orElseThrow().getAudioPath();
        assertEquals("", voiceMessage.get("content").asText());
        assertEquals("/api/chats/" + conversationId + "/messages/" + messageId + "/audio",
                voiceMessage.get("audioUrl").asText());
        try {
            mockMvc.perform(get(voiceMessage.get("audioUrl").asText()).cookie(sessionCookie(bob)))
                    .andExpect(status().isOk())
                    .andExpect(result -> assertEquals("audio/webm", result.getResponse().getContentType()))
                    .andExpect(result -> assertTrue(java.util.Arrays.equals(
                            audioBytes, result.getResponse().getContentAsByteArray())));
            mockMvc.perform(get(voiceMessage.get("audioUrl").asText()).cookie(sessionCookie(outsider)))
                    .andExpect(status().isBadRequest());
            var conversationsList = mockMvc.perform(get("/api/chats").cookie(sessionCookie(bob)))
                    .andExpect(status().isOk())
                    .andReturn();
            assertEquals("🎤 Głosówka", read(conversationsList).get(0).get("lastMessage").asText());
        } finally {
            Files.deleteIfExists(chatAudioStorage.resolve(audioPath));
        }
    }

    @Test
    void listsConversationsByLatestMessageActivity() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var alice = register("activity_alice_" + suffix);
        register("activity_bob_" + suffix);
        register("activity_carol_" + suffix);

        var aliceAccount = users.findByUsernameIgnoreCase("activity_alice_" + suffix).orElseThrow();
        var bobAccount = users.findByUsernameIgnoreCase("activity_bob_" + suffix).orElseThrow();
        var carolAccount = users.findByUsernameIgnoreCase("activity_carol_" + suffix).orElseThrow();
        var earlierConversation = conversations.save(new Conversation(aliceAccount, bobAccount));
        var laterConversation = conversations.save(new Conversation(aliceAccount, carolAccount));
        var olderMessage = new ChatMessage(laterConversation, carolAccount, "Older activity");
        ReflectionTestUtils.setField(olderMessage, "sentAt", Instant.parse("2026-01-01T00:00:00Z"));
        chatMessages.save(olderMessage);
        var latestMessage = new ChatMessage(earlierConversation, bobAccount, "Latest activity");
        ReflectionTestUtils.setField(latestMessage, "sentAt", Instant.parse("2026-01-02T00:00:00Z"));
        chatMessages.save(latestMessage);

        var response = mockMvc.perform(get("/api/chats").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();

        assertEquals(earlierConversation.getId(), read(response).get(0).get("id").asLong());
        assertEquals("Latest activity", read(response).get(0).get("lastMessage").asText());
    }

    @Test
    void loadsChatHistoryInPagesOfTwentyMessages() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceUsername = "page_alice_" + suffix;
        var bobUsername = "page_bob_" + suffix;
        var alice = register(aliceUsername);
        var bob = register(bobUsername);

        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var requestId = read(invitation).get("id").asLong();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + requestId + "/accept", bob, "{}")
                .andExpect(status().isOk());
        var opened = mockMutation(HttpMethod.POST, "/api/chats/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var conversationId = read(opened).get("id").asLong();
        var conversation = conversations.findById(conversationId).orElseThrow();
        var sender = users.findByUsernameIgnoreCase(bobUsername).orElseThrow();
        for (var index = 1; index <= 45; index++) {
            chatMessages.save(new ChatMessage(conversation, sender, "Message " + index));
        }

        var latestPage = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var latest = read(latestPage);
        assertEquals(20, latest.get("messages").size());
        assertTrue(latest.get("hasMore").asBoolean());
        assertEquals("Message 26", latest.get("messages").get(0).get("content").asText());
        assertEquals("Message 45", latest.get("messages").get(19).get("content").asText());

        var cursor = latest.get("messages").get(0).get("id").asLong();
        var olderPage = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .param("beforeMessageId", Long.toString(cursor))
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var older = read(olderPage);
        assertEquals(20, older.get("messages").size());
        assertTrue(older.get("hasMore").asBoolean());
        assertEquals("Message 6", older.get("messages").get(0).get("content").asText());
        assertEquals("Message 25", older.get("messages").get(19).get("content").asText());

        var finalCursor = older.get("messages").get(0).get("id").asLong();
        var oldestPage = mockMvc.perform(get("/api/chats/" + conversationId + "/messages")
                        .param("beforeMessageId", Long.toString(finalCursor))
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var oldest = read(oldestPage);
        assertEquals(5, oldest.get("messages").size());
        assertTrue(!oldest.get("hasMore").asBoolean());
        assertEquals("Message 1", oldest.get("messages").get(0).get("content").asText());
        assertEquals("Message 5", oldest.get("messages").get(4).get("content").asText());
    }

    @Test
    void searchesFeedAndLoadsPostsInCursorPagesOfEight() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var username = "feed_alice_" + suffix;
        var alice = register(username);
        for (var index = 0; index < 10; index++) {
            var content = index == 3 ? "Needle in the feed" : "Feed post " + index;
            mockMultipartMutation(
                    HttpMethod.POST,
                    "/api/posts",
                    alice,
                    Map.of("content", content),
                    new MockMultipartFile[0]).andExpect(status().isOk());
        }

        entityManager.flush();
        entityManager.clear();

        var firstPageResult = mockMvc.perform(get("/api/posts/feed").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var firstPage = read(firstPageResult);
        assertEquals(8, firstPage.get("posts").size());
        assertTrue(firstPage.get("hasMore").asBoolean());

        var oldestPost = firstPage.get("posts").get(7);
        var nextPageResult = mockMvc.perform(get("/api/posts/feed")
                        .param("beforeCreatedAt", oldestPost.get("createdAt").asText())
                        .param("beforeId", oldestPost.get("id").asText())
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var nextPage = read(nextPageResult);
        assertEquals(2, nextPage.get("posts").size());
        assertTrue(!nextPage.get("hasMore").asBoolean());

        var searchResult = mockMvc.perform(get("/api/posts/feed")
                        .param("search", "needle")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var searchPage = read(searchResult);
        assertEquals(1, searchPage.get("posts").size());
        assertEquals("Needle in the feed", searchPage.get("posts").get(0).get("content").asText());

        var authorSearchResult = mockMvc.perform(get("/api/posts/feed")
                        .param("search", username)
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        var authorSearch = read(authorSearchResult);
        assertEquals(8, authorSearch.get("posts").size());
        assertTrue(authorSearch.get("hasMore").asBoolean());
    }

    @Test
    void managesOwnPostsAndSharesThemOnlyWithFriends() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var aliceUsername = "post_alice_" + suffix;
        var bobUsername = "post_bob_" + suffix;
        var outsiderUsername = "post_outsider_" + suffix;
        var alice = register(aliceUsername);
        var bob = register(bobUsername);
        var outsider = register(outsiderUsername);
        var invitation = mockMutation(HttpMethod.POST, "/api/friend-requests/" + bobUsername, alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        mockMutation(HttpMethod.POST,
                "/api/friend-requests/" + read(invitation).get("id").asLong() + "/accept", bob, "{}")
                .andExpect(status().isOk());

        var created = mockMultipartMutation(
                HttpMethod.POST,
                "/api/posts",
                alice,
                Map.of("content", "Wpis ze zdjęciem"),
                pngImage())
                .andExpect(status().isOk())
                .andReturn();
        var post = read(created);
        var postId = post.get("id").asLong();
        assertEquals(aliceUsername, post.get("author").get("username").asText());
        assertEquals("Wpis ze zdjęciem", post.get("content").asText());
        assertTrue(post.get("imageUrl").asText().contains("/api/posts/" + postId + "/image"));
        assertEquals(post.get("createdAt").asText(), post.get("updatedAt").asText());

        var bobFeed = mockMvc.perform(get("/api/posts").cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(bobFeed).size());
        var feedPost = read(bobFeed).get(0);
        assertEquals(0, feedPost.get("likeCount").asInt());
        assertEquals(0, feedPost.get("commentCount").asInt());
        assertTrue(!feedPost.get("likedByCurrentUser").asBoolean());

        var liked = mockMutation(HttpMethod.PUT, "/api/posts/" + postId + "/like", bob, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(liked).get("likeCount").asInt());
        assertTrue(read(liked).get("likedByCurrentUser").asBoolean());
        var likers = mockMvc.perform(get("/api/posts/" + postId + "/likes").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(likers).size());
        assertEquals(bobUsername, read(likers).get(0).get("username").asText());
        var repeatedLike = mockMutation(HttpMethod.PUT, "/api/posts/" + postId + "/like", bob, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(repeatedLike).get("likeCount").asInt());

        var commentBody = objectMapper.createObjectNode().put("content", "  Świetny wpis!  ");
        var addedComment = mockMutation(
                HttpMethod.POST, "/api/posts/" + postId + "/comments", bob, commentBody.toString())
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("Świetny wpis!", read(addedComment).get("content").asText());
        assertEquals(bobUsername, read(addedComment).get("author").get("username").asText());
        var comments = mockMvc.perform(get("/api/posts/" + postId + "/comments")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("Świetny wpis!", read(comments).get("comments").get(0).get("content").asText());
        var commentId = read(comments).get("comments").get(0).get("id").asLong();
        assertEquals(0, read(comments).get("comments").get(0).get("likeCount").asInt());
        var likedComment = mockMutation(
                HttpMethod.PUT, "/api/posts/" + postId + "/comments/" + commentId + "/like", alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(likedComment).get("likeCount").asInt());
        assertTrue(read(likedComment).get("likedByCurrentUser").asBoolean());
        var repeatedCommentLike = mockMutation(
                HttpMethod.PUT, "/api/posts/" + postId + "/comments/" + commentId + "/like", alice, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(repeatedCommentLike).get("likeCount").asInt());
        var commentsWithLike = mockMvc.perform(get("/api/posts/" + postId + "/comments")
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(read(commentsWithLike).get("comments").get(0).get("likedByCurrentUser").asBoolean());

        var feedAfterComment = mockMvc.perform(get("/api/posts").cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(feedAfterComment).get(0).get("commentCount").asInt());
        mockMutation(HttpMethod.PUT, "/api/posts/" + postId + "/like", outsider, "{}")
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/posts/" + postId + "/likes").cookie(sessionCookie(outsider)))
                .andExpect(status().isBadRequest());
        mockMutation(HttpMethod.POST, "/api/posts/" + postId + "/comments", outsider, commentBody.toString())
                .andExpect(status().isBadRequest());
        mockMutation(
                HttpMethod.PUT,
                "/api/posts/" + postId + "/comments/" + commentId + "/like",
                outsider,
                "{}").andExpect(status().isBadRequest());

        var unlikedComment = mockMutation(
                HttpMethod.DELETE,
                "/api/posts/" + postId + "/comments/" + commentId + "/like",
                alice,
                "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(unlikedComment).get("likeCount").asInt());
        assertTrue(!read(unlikedComment).get("likedByCurrentUser").asBoolean());

        var unliked = mockMutation(HttpMethod.DELETE, "/api/posts/" + postId + "/like", bob, "{}")
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(unliked).get("likeCount").asInt());
        assertTrue(!read(unliked).get("likedByCurrentUser").asBoolean());
        var noLikers = mockMvc.perform(get("/api/posts/" + postId + "/likes").cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(noLikers).size());

        var ownPosts = mockMvc.perform(get("/api/posts/users/" + users.findByUsernameIgnoreCase(aliceUsername)
                        .orElseThrow().getId()).cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(ownPosts).size());
        mockMvc.perform(get("/api/posts").cookie(sessionCookie(outsider)))
                .andExpect(status().isOk())
                .andExpect(result -> assertEquals(0, read(result).size()));
        mockMvc.perform(get("/api/posts/" + postId + "/image").cookie(sessionCookie(bob)))
                .andExpect(status().isOk())
                .andExpect(result -> assertEquals("image/png", result.getResponse().getContentType()));
        mockMvc.perform(get("/api/posts/" + postId + "/image").cookie(sessionCookie(outsider)))
                .andExpect(status().isBadRequest());

        var updated = mockMultipartMutation(
                HttpMethod.PUT,
                "/api/posts/" + postId,
                alice,
                Map.of("content", "Zmieniony wpis"),
                new MockMultipartFile[0])
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("Zmieniony wpis", read(updated).get("content").asText());
        assertTrue(read(updated).get("imageUrl").asText().contains("/image"));

        var imageRemoved = mockMultipartMutation(
                HttpMethod.PUT,
                "/api/posts/" + postId,
                alice,
                Map.of("content", "Wpis bez zdjęcia", "removeImage", "true"),
                new MockMultipartFile[0])
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(read(imageRemoved).get("imageUrl").isNull());

        mockMultipartMutation(
                HttpMethod.POST, "/api/posts", alice, Map.of("content", ""), new MockMultipartFile[0])
                .andExpect(status().isBadRequest());
        mockMutation(HttpMethod.DELETE, "/api/posts/" + postId, bob, "{}")
                .andExpect(status().isBadRequest());
        mockMutation(
                HttpMethod.PUT, "/api/posts/" + postId + "/comments/" + commentId + "/like", bob, "{}")
                .andExpect(status().isOk());
        mockMutation(HttpMethod.DELETE, "/api/posts/" + postId, alice, "{}")
                .andExpect(status().isNoContent());
        assertEquals(0, postCommentLikes.count());
        var afterDelete = mockMvc.perform(get("/api/posts/users/"
                        + users.findByUsernameIgnoreCase(aliceUsername).orElseThrow().getId())
                        .cookie(sessionCookie(alice)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(afterDelete).size());
    }

    @Test
    void requiresCsrfTokenForRegistration() throws Exception {
        var body = objectMapper.createObjectNode()
                .put("username", "missing_csrf")
                .put("email", "missing-csrf@example.test")
                .put("password", "password123")
                .put("displayName", "Missing CSRF");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorCanResetUserPasswordOnlyWithTheirOwnPassword() throws Exception {
        var administrator = register("reset_admin");
        var user = register("reset_user");
        var otherAdmin = register("reset_other_admin");
        var adminAccount = users.findByUsernameIgnoreCase("reset_admin").orElseThrow();
        adminAccount.setRole(UserRole.ADMIN);
        users.save(adminAccount);
        var otherAdminAccount = users.findByUsernameIgnoreCase("reset_other_admin").orElseThrow();
        otherAdminAccount.setRole(UserRole.ADMIN);
        users.save(otherAdminAccount);
        var target = users.findByUsernameIgnoreCase("reset_user").orElseThrow();
        var path = "/api/admin/users/" + target.getId() + "/password";
        var body = objectMapper.createObjectNode()
                .put("currentPassword", "password123")
                .put("newPassword", "newpassword123");

        mockMutation(HttpMethod.PUT, path, user, body.toString())
                .andExpect(status().isForbidden());
        var wrongPassword = body.deepCopy().put("currentPassword", "wrongpassword");
        mockMutation(HttpMethod.PUT, path, administrator, wrongPassword.toString())
                .andExpect(status().isBadRequest());
        var oversized = body.deepCopy().put("newPassword", "😀".repeat(19));
        mockMutation(HttpMethod.PUT, path, administrator, oversized.toString())
                .andExpect(status().isBadRequest());
        mockMutation(HttpMethod.PUT, "/api/admin/users/" + otherAdminAccount.getId() + "/password",
                administrator, body.toString()).andExpect(status().isBadRequest());
        mockMutation(HttpMethod.PUT, path, administrator, body.toString())
                .andExpect(status().isNoContent());

        var login = objectMapper.createObjectNode()
                .put("username", "reset_user")
                .put("password", "password123");
        mockMutation(HttpMethod.POST, "/api/auth/login", null, login.toString())
                .andExpect(status().isUnauthorized());
        login.put("password", "newpassword123");
        mockMutation(HttpMethod.POST, "/api/auth/login", null, login.toString())
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(user)))
                .andExpect(status().isOk());
    }

    @Test
    void munioCanModeratePostsAndDeleteUsersButUsersCannotAccessAdminEndpoints() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var admin = register("munio");
        var targetUsername = "moderated_" + suffix;
        var target = register(targetUsername);
        var other = register("other_" + suffix);
        var adminUser = users.findByUsernameIgnoreCase("munio").orElseThrow();
        adminUser.setRole(UserRole.ADMIN);
        users.save(adminUser);
        var adminId = adminUser.getId();
        var targetUser = users.findByUsernameIgnoreCase(targetUsername).orElseThrow();
        var otherUser = users.findByUsernameIgnoreCase("other_" + suffix).orElseThrow();
        mockMutation(
                HttpMethod.PUT, "/api/users/" + targetUser.getId() + "/follow", other, "{}")
                .andExpect(status().isOk());

        var ownProfile = mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(read(ownProfile).get("admin").asBoolean());
        var adminUsers = mockMvc.perform(get("/api/admin/users").cookie(sessionCookie(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(StreamSupport.stream(read(adminUsers).spliterator(), false)
                .anyMatch(user -> targetUsername.equals(user.get("username").asText())));
        mockMvc.perform(get("/api/admin/users").cookie(sessionCookie(target)))
                .andExpect(status().isForbidden());

        var invitation = mockMutation(
                HttpMethod.POST, "/api/friend-requests/" + otherUser.getUsername(), target, "{}")
                .andExpect(status().isOk())
                .andReturn();
        mockMutation(
                HttpMethod.POST,
                "/api/friend-requests/" + read(invitation).get("id").asLong() + "/accept",
                other,
                "{}").andExpect(status().isOk());

        var imagePost = mockMultipartMutation(
                HttpMethod.POST, "/api/posts", target, Map.of("content", ""), pngImage())
                .andExpect(status().isOk())
                .andReturn();
        var imagePostId = read(imagePost).get("id").asLong();
        var adminPosts = mockMvc.perform(get("/api/admin/posts").cookie(sessionCookie(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(StreamSupport.stream(read(adminPosts).spliterator(), false)
                .anyMatch(post -> post.get("id").asLong() == imagePostId));
        mockMvc.perform(get("/api/posts/" + imagePostId + "/image").cookie(sessionCookie(admin)))
                .andExpect(status().isOk());
        mockMutation(HttpMethod.DELETE, "/api/admin/posts/" + imagePostId, admin, "{}")
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/posts/" + imagePostId + "/image").cookie(sessionCookie(admin)))
                .andExpect(status().isBadRequest());

        var targetPost = mockMultipartMutation(
                HttpMethod.POST, "/api/posts", target, Map.of("content", "Treść do usunięcia"),
                new MockMultipartFile[0]).andExpect(status().isOk()).andReturn();
        var targetPostId = read(targetPost).get("id").asLong();
        var otherPost = mockMultipartMutation(
                HttpMethod.POST, "/api/posts", other, Map.of("content", "Wpis znajomego"),
                new MockMultipartFile[0]).andExpect(status().isOk()).andReturn();
        var otherPostId = read(otherPost).get("id").asLong();
        mockMutation(HttpMethod.PUT, "/api/posts/" + targetPostId + "/like", other, "{}")
                .andExpect(status().isOk());
        mockMutation(HttpMethod.PUT, "/api/posts/" + otherPostId + "/like", target, "{}")
                .andExpect(status().isOk());
        var targetComment = objectMapper.createObjectNode().put("content", "Komentarz usuwanego");
        var addedTargetComment = mockMutation(HttpMethod.POST, "/api/posts/" + otherPostId + "/comments",
                target, targetComment.toString()).andExpect(status().isOk()).andReturn();
        var targetCommentId = read(addedTargetComment).get("id").asLong();
        mockMutation(
                HttpMethod.PUT,
                "/api/posts/" + otherPostId + "/comments/" + targetCommentId + "/like",
                admin,
                "{}").andExpect(status().isOk());
        var otherComment = mockMutation(HttpMethod.POST, "/api/posts/" + otherPostId + "/comments",
                other, objectMapper.createObjectNode().put("content", "Komentarz znajomego").toString())
                .andExpect(status().isOk()).andReturn();
        mockMutation(
                HttpMethod.PUT,
                "/api/posts/" + otherPostId + "/comments/" + read(otherComment).get("id").asLong() + "/like",
                target,
                "{}").andExpect(status().isOk());
        var directConversation = conversations.save(new Conversation(targetUser, otherUser));
        chatMessages.save(new ChatMessage(directConversation, targetUser, "Wiadomość do usunięcia"));
        var storedVoice = chatAudioStorage.store(new MockMultipartFile(
                "audio", "voice.webm", "audio/webm", new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}));
        chatMessages.save(new ChatMessage(directConversation, targetUser, "", null, storedVoice));
        var groupConversation = conversations.save(new Conversation(
                adminUser,
                Set.of(targetUser, otherUser, adminUser),
                "Testowa grupa"));
        var targetMessage = chatMessages.save(new ChatMessage(groupConversation, targetUser, "Wpis usuniętego"));
        var remainingMessage = chatMessages.save(new ChatMessage(groupConversation, otherUser, "Wpis pozostałego"));
        remainingMessage.setReplyTo(targetMessage);
        chatMessages.save(remainingMessage);
        chatMessageReadReceipts.save(new ChatMessageReadReceipt(targetMessage, otherUser, Instant.now()));
        chatMessageReadReceipts.save(new ChatMessageReadReceipt(remainingMessage, targetUser, Instant.now()));

        mockMutation(HttpMethod.DELETE, "/api/admin/users/" + targetUser.getId(), admin, "{}")
                .andExpect(status().isNoContent());
        assertTrue(users.findById(targetUser.getId()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> chatAudioStorage.resolve(storedVoice));
        assertEquals(1, chatMessages.count());
        entityManager.flush();
        entityManager.clear();
        assertEquals(null, chatMessages.findById(remainingMessage.getId()).orElseThrow().getReplyTo());
        assertEquals(0, chatMessageReadReceipts.count());
        assertEquals(0, postLikes.count());
        assertEquals(1, postComments.count());
        assertEquals(0, postCommentLikes.count());
        var remainingPosts = mockMvc.perform(get("/api/admin/posts").cookie(sessionCookie(admin)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(remainingPosts).size());
        assertEquals(otherPostId, read(remainingPosts).get(0).get("id").asLong());
        var remainingConversations = mockMvc.perform(get("/api/chats").cookie(sessionCookie(other)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, read(remainingConversations).size());
        assertTrue(read(remainingConversations).get(0).get("group").asBoolean());
        var remainingFriends = mockMvc.perform(get("/api/friends").cookie(sessionCookie(other)))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(0, read(remainingFriends).size());
        mockMutation(HttpMethod.DELETE, "/api/admin/users/" + adminId, admin, "{}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingUploadedPhotoReturnsBadRequestInsteadOfAuthenticationError() throws Exception {
        var user = register("missingphoto");
        var response = mockMultipartMutation(
                HttpMethod.PUT, "/api/profile/photo", user, Map.of())
                .andExpect(status().isBadRequest())
                .andReturn();

        assertEquals("Nie otrzymano pliku. Wybierz go ponownie i spróbuj jeszcze raz.",
                read(response).get("message").asText());
        var chatResponse = mockMultipartMutation(
                HttpMethod.POST, "/api/chats/1/messages/image", user, Map.of())
                .andExpect(status().isBadRequest())
                .andReturn();
        assertEquals("Nie otrzymano pliku. Wybierz go ponownie i spróbuj jeszcze raz.",
                read(chatResponse).get("message").asText());
        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(user)))
                .andExpect(status().isOk());
    }

    @Test
    void logoutClearsCookieWithoutRequiringAnUnexpiredSession() throws Exception {
        var response = mockMutation(HttpMethod.POST, "/api/auth/logout", null, "{}")
                .andExpect(status().isOk())
                .andReturn();
        var cookieHeader = response.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith(JwtAuthenticationFilter.COOKIE_NAME + "="))
                .findFirst().orElseThrow();

        assertTrue(cookieHeader.contains("Max-Age=0"));
    }

    @Test
    void eventsProtectInvitationsPhotosAndPostsAndAllowChangingAttendance() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var owner = register("event_owner_" + suffix);
        var friendName = "event_friend_" + suffix;
        var friend = register(friendName);
        var outsiderName = "event_other_" + suffix;
        var outsider = register(outsiderName);
        var friendId = users.findByUsernameIgnoreCase(friendName).orElseThrow().getId();
        var outsiderId = users.findByUsernameIgnoreCase(outsiderName).orElseThrow().getId();
        var invite = mockMutation(HttpMethod.POST, "/api/friend-requests/" + friendName, owner, "{}")
                .andExpect(status().isOk()).andReturn();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + read(invite).get("id").asLong()
                + "/accept", friend, "{}").andExpect(status().isOk());

        var body = objectMapper.createObjectNode().put("title", "Spotkanie").put("location", "Park")
                .put("description", "Zapraszamy").put("startsAt", "2030-01-01T12:00:00Z");
        body.putArray("inviteeIds").add(outsiderId);
        mockMutation(HttpMethod.POST, "/api/events", owner, body.toString()).andExpect(status().isBadRequest());
        body.putArray("inviteeIds").add(friendId);
        var created = mockMutation(HttpMethod.POST, "/api/events", owner, body.toString())
                .andExpect(status().isOk()).andReturn();
        var eventId = read(created).get("id").asLong();
        var eventPath = "/api/events/" + eventId;
        mockMutation(HttpMethod.POST, eventPath + "/invitations", owner,
                "{\"inviteeIds\":[" + friendId + "]}").andExpect(status().isBadRequest());
        mockMutation(HttpMethod.POST, eventPath + "/invitations", friend,
                "{\"inviteeIds\":[" + outsiderId + "]}").andExpect(status().isForbidden());
        var list = mockMvc.perform(get("/api/events").cookie(sessionCookie(friend)))
                .andExpect(status().isOk()).andReturn();
        assertEquals("PENDING", read(list).get(0).get("ownStatus").asText());
        var notices = mockMvc.perform(get("/api/notifications").cookie(sessionCookie(friend)))
                .andExpect(status().isOk()).andReturn();
        assertTrue(StreamSupport.stream(read(notices).spliterator(), false).anyMatch(item ->
                "EVENT_INVITATION".equals(item.get("type").asText()) && item.get("eventId").asLong() == eventId));

        mockMultipartMutation(HttpMethod.PUT, eventPath + "/cover", owner, Map.of(), pngImage())
                .andExpect(status().isOk());
        mockMultipartMutation(HttpMethod.PUT, eventPath + "/cover", owner, Map.of(),
                new MockMultipartFile("image", "bad.png", "image/png", new byte[] {1, 2, 3}))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(eventPath + "/cover").cookie(sessionCookie(friend))).andExpect(status().isOk());
        mockMvc.perform(get(eventPath).cookie(sessionCookie(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(get(eventPath + "/cover").cookie(sessionCookie(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(get(eventPath + "/posts").cookie(sessionCookie(friend))).andExpect(status().isForbidden());
        mockMultipartMutation(HttpMethod.POST, eventPath + "/posts", friend, Map.of("content", "Hej"))
                .andExpect(status().isForbidden());
        mockMutation(HttpMethod.PUT, eventPath + "/response", friend, "{\"status\":\"ACCEPTED\"}")
                .andExpect(status().isOk());
        var post = mockMultipartMutation(HttpMethod.POST, eventPath + "/posts", friend,
                Map.of("content", "Zdjęcie"), pngImage()).andExpect(status().isOk()).andReturn();
        var postId = read(post).get("id").asLong();
        mockMvc.perform(get(eventPath + "/posts/" + postId + "/image").cookie(sessionCookie(friend)))
                .andExpect(status().isOk());
        mockMvc.perform(get(eventPath + "/posts/" + postId + "/image").cookie(sessionCookie(outsider)))
                .andExpect(status().isForbidden());
        mockMutation(HttpMethod.PUT, eventPath + "/response", friend, "{\"status\":\"DECLINED\"}")
                .andExpect(status().isOk());
        mockMvc.perform(get(eventPath + "/posts/" + postId + "/image").cookie(sessionCookie(friend)))
                .andExpect(status().isForbidden());
        mockMutation(HttpMethod.PUT, eventPath + "/response", friend, "{\"status\":\"ACCEPTED\"}")
                .andExpect(status().isOk());
        var posts = mockMvc.perform(get(eventPath + "/posts").cookie(sessionCookie(friend)))
                .andExpect(status().isOk()).andReturn();
        assertEquals("Zdjęcie", read(posts).get("posts").get(0).get("content").asText());
        mockMutation(HttpMethod.DELETE, eventPath, friend, "{}").andExpect(status().isForbidden());
        mockMutation(HttpMethod.DELETE, eventPath, owner, "{}").andExpect(status().isNoContent());
    }

    @Test
    void eventsInviteAllFriendsAndRejectInvalidBatches() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var ownerName = "bulk_" + suffix;
        var owner = register(ownerName);
        var ownerAccount = users.findByUsernameIgnoreCase(ownerName).orElseThrow();
        var friendIds = new ArrayList<Long>();
        for (int i = 0; i < 200; i++) {
            var name = "f" + i + "_" + suffix;
            var friend = users.save(new UserAccount(name, name + "@example.test", "hash", name));
            var friendship = i % 2 == 0 ? new Friendship(ownerAccount, friend) : new Friendship(friend, ownerAccount);
            friendship.setStatus(Friendship.Status.ACCEPTED);
            friendships.save(friendship);
            friendIds.add(friend.getId());
        }
        var outsider = users.save(new UserAccount("other_" + suffix, "other_" + suffix + "@example.test", "hash", "Other"));
        var body = objectMapper.createObjectNode().put("title", "Spotkanie").put("location", "Park")
                .put("startsAt", "2030-01-01T12:00:00Z");
        body.set("inviteeIds", objectMapper.valueToTree(friendIds));
        var created = mockMutation(HttpMethod.POST, "/api/events", owner, body.toString())
                .andExpect(status().isOk()).andReturn();
        assertEquals(200, read(created).get("participants").size());
        var firstEventId = read(created).get("id").asLong();
        var notificationCount = entityManager.createQuery(
                        "select count(n) from UserNotification n where n.eventId = :eventId", Long.class)
                .setParameter("eventId", firstEventId).getSingleResult();
        assertEquals(200L, notificationCount);

        body.remove("inviteeIds");
        var empty = mockMutation(HttpMethod.POST, "/api/events", owner, body.toString())
                .andExpect(status().isOk()).andReturn();
        var path = "/api/events/" + read(empty).get("id").asLong();
        var invalid = objectMapper.createObjectNode();
        invalid.putArray("inviteeIds").add(friendIds.get(0)).add(outsider.getId());
        mockMutation(HttpMethod.POST, path + "/invitations", owner, invalid.toString())
                .andExpect(status().isBadRequest());
        invalid.putArray("inviteeIds").add(friendIds.get(0)).add(friendIds.get(0));
        mockMutation(HttpMethod.POST, path + "/invitations", owner, invalid.toString())
                .andExpect(status().isBadRequest());
        invalid.putArray("inviteeIds").add(friendIds.get(0)).addNull();
        mockMutation(HttpMethod.POST, path + "/invitations", owner, invalid.toString())
                .andExpect(status().isBadRequest());
        invalid.putArray("inviteeIds").add(friendIds.get(0)).add(ownerAccount.getId());
        mockMutation(HttpMethod.POST, path + "/invitations", owner, invalid.toString())
                .andExpect(status().isBadRequest());
        var unchanged = mockMvc.perform(get(path).cookie(sessionCookie(owner)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(0, read(unchanged).get("participants").size());
        invalid.set("inviteeIds", objectMapper.valueToTree(friendIds));
        var invited = mockMutation(HttpMethod.POST, path + "/invitations", owner, invalid.toString())
                .andExpect(status().isOk()).andReturn();
        assertEquals(200, read(invited).get("participants").size());
        mockMutation(HttpMethod.POST, path + "/invitations", owner, invalid.toString())
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletingUsersRemovesTheirEventsInvitationsAndEventPosts() throws Exception {
        var suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        var adminName = "event_admin_" + suffix;
        var admin = register(adminName);
        var adminAccount = users.findByUsernameIgnoreCase(adminName).orElseThrow();
        adminAccount.setRole(UserRole.ADMIN);
        users.save(adminAccount);
        var ownerName = "event_del_" + suffix;
        var owner = register(ownerName);
        var guestName = "event_guest_" + suffix;
        var guest = register(guestName);
        var guestId = users.findByUsernameIgnoreCase(guestName).orElseThrow().getId();
        var ownerId = users.findByUsernameIgnoreCase(ownerName).orElseThrow().getId();
        var invite = mockMutation(HttpMethod.POST, "/api/friend-requests/" + guestName, owner, "{}")
                .andExpect(status().isOk()).andReturn();
        mockMutation(HttpMethod.POST, "/api/friend-requests/" + read(invite).get("id").asLong()
                + "/accept", guest, "{}").andExpect(status().isOk());
        var body = objectMapper.createObjectNode().put("title", "Wydarzenie").put("location", "Park")
                .put("startsAt", "2030-01-01T12:00:00Z");
        body.putArray("inviteeIds").add(guestId);
        var event = mockMutation(HttpMethod.POST, "/api/events", owner, body.toString())
                .andExpect(status().isOk()).andReturn();
        var path = "/api/events/" + read(event).get("id").asLong();
        mockMutation(HttpMethod.PUT, path + "/response", guest, "{\"status\":\"ACCEPTED\"}")
                .andExpect(status().isOk());
        mockMultipartMutation(HttpMethod.POST, path + "/posts", guest, Map.of("content", "Gość"), pngImage())
                .andExpect(status().isOk());
        mockMultipartMutation(HttpMethod.PUT, path + "/cover", owner, Map.of(), pngImage())
                .andExpect(status().isOk());
        mockMutation(HttpMethod.DELETE, "/api/admin/users/" + guestId, admin, "{}")
                .andExpect(status().isNoContent());
        var posts = mockMvc.perform(get(path + "/posts").cookie(sessionCookie(owner)))
                .andExpect(status().isOk()).andReturn();
        assertEquals(0, read(posts).get("posts").size());
        mockMutation(HttpMethod.DELETE, "/api/admin/users/" + ownerId, admin, "{}")
                .andExpect(status().isNoContent());
        entityManager.flush();
        assertTrue(users.findById(ownerId).isEmpty());
    }

    private String register(String username) throws Exception {
        var requestBody = objectMapper.createObjectNode()
                .put("username", username)
                .put("email", username + "@example.test")
                .put("password", "password123")
                .put("displayName", username);
        var result = mockMutation(HttpMethod.POST, "/api/auth/register", null, requestBody.toString())
                .andExpect(status().isOk())
                .andReturn();
        var cookieHeader = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(value -> value.startsWith(JwtAuthenticationFilter.COOKIE_NAME + "="))
                .findFirst().orElseThrow();
        return cookieHeader.substring(JwtAuthenticationFilter.COOKIE_NAME.length() + 1,
                cookieHeader.indexOf(';'));
    }

    private org.springframework.test.web.servlet.ResultActions mockMutation(
            HttpMethod method, String path, String session, String body) throws Exception {
        var csrfResult = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var csrfToken = read(csrfResult).get("token").asText();
        var request = request(method, path)
                .cookie(new Cookie("XSRF-TOKEN", csrfToken))
                .header("X-XSRF-TOKEN", csrfToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (session != null) {
            request.cookie(sessionCookie(session));
        }
        return mockMvc.perform(request);
    }

    private org.springframework.test.web.servlet.ResultActions mockMultipartMutation(
            HttpMethod method,
            String path,
            String session,
            Map<String, String> parameters,
            MockMultipartFile... files) throws Exception {
        var csrfResult = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var csrfToken = read(csrfResult).get("token").asText();
        var multipartRequest = multipart(path);
        for (var file : files) {
            multipartRequest.file(file);
        }
        parameters.forEach(multipartRequest::param);
        multipartRequest.cookie(new Cookie("XSRF-TOKEN", csrfToken))
                .header("X-XSRF-TOKEN", csrfToken);
        if (session != null) {
            multipartRequest.cookie(sessionCookie(session));
        }
        if (method != HttpMethod.POST) {
            multipartRequest.with(request -> {
                request.setMethod(method.name());
                return request;
            });
        }
        return mockMvc.perform(multipartRequest);
    }

    private MockMultipartFile pngImage() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("image", "post.png", MediaType.IMAGE_PNG_VALUE, bytes.toByteArray());
    }

    private Cookie sessionCookie(String value) {
        return new Cookie(JwtAuthenticationFilter.COOKIE_NAME, value);
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
