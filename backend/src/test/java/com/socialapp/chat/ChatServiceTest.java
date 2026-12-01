package com.socialapp.chat;

import com.socialapp.friends.Friendship;
import com.socialapp.friends.FriendshipRepository;
import com.socialapp.notifications.UserNotificationService;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import com.socialapp.user.UserPresenceService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final ChatMessageRepository messages = mock(ChatMessageRepository.class);
    private final ChatMessageReactionRepository messageReactions = mock(ChatMessageReactionRepository.class);
    private final ChatMessageReadReceiptRepository readReceipts = mock(ChatMessageReadReceiptRepository.class);
    private final FriendshipRepository friendships = mock(FriendshipRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserNotificationService notifications = mock(UserNotificationService.class);
    private final ChatImageStorageService images = mock(ChatImageStorageService.class);
    private final ChatAudioStorageService audio = mock(ChatAudioStorageService.class);
    private final UserPresenceService presence = mock(UserPresenceService.class);
    private final GroupNicknameRepository groupNicknames = mock(GroupNicknameRepository.class);
    private final GroupCardService groupCards = mock(GroupCardService.class);
    private final ChatService service = new ChatService(
            conversations, messages, messageReactions, readReceipts,
            friendships, users, notifications, images, audio, presence, groupNicknames, groupCards);

    @Test
    void doesNotOpenConversationWithNonFriend() {
        var currentUser = mock(UserAccount.class);
        var target = mock(UserAccount.class);
        when(users.findByUsernameIgnoreCase("target")).thenReturn(Optional.of(target));
        when(friendships.findBetween(currentUser, target)).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class, () -> service.openConversation("target", currentUser));
        verify(conversations, never()).save(any(Conversation.class));
    }

    @Test
    void opensConversationWithAcceptedFriend() {
        var currentUser = mock(UserAccount.class);
        var friend = mock(UserAccount.class);
        var friendship = mock(Friendship.class);
        var conversation = new Conversation(currentUser, friend);
        when(currentUser.getId()).thenReturn(1L);
        when(currentUser.getUsername()).thenReturn("ada");
        when(friend.getId()).thenReturn(2L);
        when(friend.getUsername()).thenReturn("friend");
        when(users.findByUsernameIgnoreCase("friend")).thenReturn(Optional.of(friend));
        when(friendships.findBetween(currentUser, friend)).thenReturn(List.of(friendship));
        when(friendship.getStatus()).thenReturn(Friendship.Status.ACCEPTED);
        when(conversations.findByFirstUserAndSecondUser(currentUser, friend)).thenReturn(Optional.empty());
        when(conversations.save(any(Conversation.class))).thenReturn(conversation);
        when(messages.findTop1ByConversationOrderByIdDesc(conversation)).thenReturn(List.of());

        var result = service.openConversation("friend", currentUser);

        assertEquals("friend", result.friend().username());
        verify(conversations).save(any(Conversation.class));
    }

    @Test
    void createsNotificationForTheRecipientWhenMessageIsSent() {
        var sender = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        var friendship = mock(Friendship.class);
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(false);
        when(conversation.otherUser(sender)).thenReturn(recipient);
        when(conversation.getId()).thenReturn(7L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, recipient));
        when(sender.getId()).thenReturn(1L);
        when(recipient.getId()).thenReturn(2L);
        when(friendships.findBetween(sender, recipient)).thenReturn(List.of(friendship));
        when(friendship.getStatus()).thenReturn(Friendship.Status.ACCEPTED);
        when(messages.save(any(ChatMessage.class)))
                .thenReturn(new ChatMessage(conversation, sender, "Hello!"));

        service.send(new SendMessageRequest(7L, " Hello! "), sender);

        verify(notifications).notifyNewMessage(sender, recipient, 7L, null, "Hello!");
    }

    @Test
    void skipsNotificationsWhenRecipientIsViewingTheConversation() {
        var sender = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        var friendship = mock(Friendship.class);
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(false);
        when(conversation.otherUser(sender)).thenReturn(recipient);
        when(conversation.getId()).thenReturn(7L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, recipient));
        when(sender.getId()).thenReturn(1L);
        when(recipient.getId()).thenReturn(2L);
        when(recipient.getUsername()).thenReturn("bea");
        when(friendships.findBetween(sender, recipient)).thenReturn(List.of(friendship));
        when(friendship.getStatus()).thenReturn(Friendship.Status.ACCEPTED);
        when(messages.save(any(ChatMessage.class)))
                .thenReturn(new ChatMessage(conversation, sender, "Hello!"));
        when(presence.isViewingConversation("bea", 7L)).thenReturn(true);

        service.send(new SendMessageRequest(7L, "Hello!"), sender);

        verify(notifications, never()).notifyNewMessage(any(), any(), any(), any(), any());
    }

    @Test
    void createsAnImageMessageAndUsesAnImageNotificationPreview() throws Exception {
        var sender = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        var friendship = mock(Friendship.class);
        var image = new MockMultipartFile("image", "photo.png", "image/png", new byte[] {1});
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(false);
        when(conversation.otherUser(sender)).thenReturn(recipient);
        when(conversation.getId()).thenReturn(7L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, recipient));
        when(sender.getId()).thenReturn(1L);
        when(recipient.getId()).thenReturn(2L);
        when(friendships.findBetween(sender, recipient)).thenReturn(List.of(friendship));
        when(friendship.getStatus()).thenReturn(Friendship.Status.ACCEPTED);
        when(images.store(image)).thenReturn("image.png");
        when(messages.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.sendImage(7L, " Caption ", image, sender);

        assertEquals("Caption", result.content());
        var savedMessage = ArgumentCaptor.forClass(ChatMessage.class);
        verify(messages).save(savedMessage.capture());
        assertEquals("image.png", savedMessage.getValue().getImagePath());
        verify(notifications).notifyNewMessage(sender, recipient, 7L, null, "Caption");
    }

    @Test
    void createsAVoiceMessageAndUsesAVoiceNotificationPreview() throws Exception {
        var sender = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        var friendship = mock(Friendship.class);
        var voice = new MockMultipartFile(
                "audio", "voice.webm", "audio/webm", new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3});
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(false);
        when(conversation.otherUser(sender)).thenReturn(recipient);
        when(conversation.getId()).thenReturn(7L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, recipient));
        when(sender.getId()).thenReturn(1L);
        when(recipient.getId()).thenReturn(2L);
        when(friendships.findBetween(sender, recipient)).thenReturn(List.of(friendship));
        when(friendship.getStatus()).thenReturn(Friendship.Status.ACCEPTED);
        when(audio.store(voice)).thenReturn("voice.webm");
        when(messages.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.sendAudio(7L, voice, sender);

        assertEquals("", result.content());
        var savedMessage = ArgumentCaptor.forClass(ChatMessage.class);
        verify(messages).save(savedMessage.capture());
        assertEquals("voice.webm", savedMessage.getValue().getAudioPath());
        verify(notifications).notifyNewMessage(sender, recipient, 7L, null, "🎤 Głosówka");
    }

    @Test
    void attachesRepliesToMediaAndValidatesBeforeStoringFiles() throws Exception {
        var sender = mock(UserAccount.class);
        var participant = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        var image = new MockMultipartFile("image", "photo.png", "image/png", new byte[] {1});
        var voice = new MockMultipartFile("audio", "voice.webm", "audio/webm", new byte[] {1});
        var original = new ChatMessage(conversation, sender, "Pierwsza");
        ReflectionTestUtils.setField(original, "id", 42L);
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(true);
        when(conversation.getId()).thenReturn(7L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, participant));
        when(sender.getId()).thenReturn(1L);
        when(participant.getId()).thenReturn(2L);
        when(messages.findByIdAndConversation(42L, conversation)).thenReturn(Optional.of(original));
        when(messages.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(images.store(image)).thenReturn("image.png");
        when(audio.store(voice)).thenReturn("voice.webm");

        assertThrows(IllegalArgumentException.class, () -> service.sendImage(7L, "", image, sender, false, false, 99L));
        assertThrows(IllegalArgumentException.class, () -> service.sendAudio(7L, voice, sender, 99L));
        verify(images, never()).store(image);
        verify(audio, never()).store(voice);
        assertEquals(42L, service.sendImage(7L, "", image, sender, false, false, 42L).replyTo().id());
        assertEquals(42L, service.sendAudio(7L, voice, sender, 42L).replyTo().id());
    }

    @Test
    void sendsGroupMessageAndNotifiesEveryOtherParticipant() {
        var sender = mock(UserAccount.class);
        var participant = mock(UserAccount.class);
        var anotherParticipant = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(true);
        when(conversation.getId()).thenReturn(7L);
        when(sender.getId()).thenReturn(1L);
        when(participant.getId()).thenReturn(2L);
        when(anotherParticipant.getId()).thenReturn(3L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, participant, anotherParticipant));
        when(messages.save(any(ChatMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.send(new SendMessageRequest(7L, " Hello group! "), sender);

        verify(notifications).notifyNewMessage(sender, participant, 7L, null, "Hello group!");
        verify(notifications).notifyNewMessage(sender, anotherParticipant, 7L, null, "Hello group!");
    }

    @Test
    void deniesGroupMessageAccessToNonParticipant() {
        var outsider = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(outsider)).thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> service.send(new SendMessageRequest(7L, "Hello!"), outsider));
        verify(messages, never()).save(any(ChatMessage.class));
    }

    @Test
    void hidesAnonymousGroupMessageAuthorAndSkipsActorNotification() {
        var sender = mock(UserAccount.class);
        var participant = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        when(conversations.findById(9L)).thenReturn(Optional.of(conversation));
        when(conversation.includes(sender)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(true);
        when(conversation.getId()).thenReturn(9L);
        when(conversation.getParticipants()).thenReturn(List.of(sender, participant));
        when(messages.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.send(
                new SendMessageRequest(9L, "Sekret", false, true), sender);

        assertTrue(result.anonymous());
        assertNull(result.senderUsername());
        verify(notifications, never()).notifyNewMessage(any(), any(), any(), any(), any());
    }

    @Test
    void recipientCanUpdateScratchProgress() {
        var sender = mock(UserAccount.class);
        var recipient = mock(UserAccount.class);
        var conversation = mock(Conversation.class);
        when(sender.getId()).thenReturn(1L);
        when(recipient.getId()).thenReturn(2L);
        when(conversation.includes(recipient)).thenReturn(true);
        when(conversation.isGroup()).thenReturn(false);
        when(conversation.otherUser(recipient)).thenReturn(sender);
        when(conversation.getId()).thenReturn(7L);
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        var friendship = mock(Friendship.class);
        when(friendship.getStatus()).thenReturn(Friendship.Status.ACCEPTED);
        when(friendships.findBetween(recipient, sender)).thenReturn(List.of(friendship));
        var message = new ChatMessage(
                conversation, sender, "Niespodzianka", null, null, false, true);
        when(messages.findById(11L)).thenReturn(Optional.of(message));
        when(messageReactions.findByMessage_IdOrderByIdAsc(11L)).thenReturn(List.of());

        var path = "[{\"x\":10,\"y\":20,\"break\":true}]";
        var result = service.updateScratch(7L, 11L, path, recipient);

        assertEquals(path, result.scratchPath());
        assertFalse(result.anonymous());
    }

    @Test
    void transfersCrownAfterEnoughPeerReactions() {
        var holder = mock(UserAccount.class);
        var challenger = mock(UserAccount.class);
        var voterOne = mock(UserAccount.class);
        var voterTwo = mock(UserAccount.class);
        when(holder.getId()).thenReturn(1L);
        when(holder.getUsername()).thenReturn("holder");
        when(challenger.getId()).thenReturn(2L);
        when(challenger.getUsername()).thenReturn("challenger");
        when(voterOne.getId()).thenReturn(3L);
        when(voterOne.getUsername()).thenReturn("one");
        when(voterTwo.getId()).thenReturn(4L);
        when(voterTwo.getUsername()).thenReturn("two");
        var conversation = new Conversation(
                holder, Set.of(holder, challenger, voterOne, voterTwo), "Paczka", "Król dramatu");
        ReflectionTestUtils.setField(conversation, "id", 7L);
        var message = new ChatMessage(
                conversation, challenger, "Moja zwykła wiadomość", null, null, false, false);
        ReflectionTestUtils.setField(message, "id", 12L);
        var reactions = List.of(
                new ChatMessageReaction(message, voterOne, "👍"),
                new ChatMessageReaction(message, voterTwo, "😂"),
                new ChatMessageReaction(message, holder, "😮"));
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(messages.findById(12L)).thenReturn(Optional.of(message));
        when(messages.findByConversation(conversation)).thenReturn(List.of(message));
        when(messageReactions.findByMessageAndUser(message, voterTwo)).thenReturn(Optional.empty());
        when(messageReactions.findByMessage_IdOrderByIdAsc(12L)).thenReturn(reactions);
        when(messageReactions.findByMessage_IdIn(List.of(12L))).thenReturn(reactions);

        var result = service.toggleReaction(7L, 12L, "👍", voterTwo);

        assertEquals("challenger", conversation.getCrownHolder().getUsername());
        assertEquals("challenger", result.crownHolderUsername());
        verify(notifications).notifyCrownTransfer(holder, challenger, 7L);
    }

    @Test
    void awardsCrownToNewerMessageWhenReactionCountsTie() {
        var holder = mock(UserAccount.class);
        var challenger = mock(UserAccount.class);
        var other = mock(UserAccount.class);
        when(holder.getId()).thenReturn(1L);
        when(holder.getUsername()).thenReturn("holder");
        when(challenger.getId()).thenReturn(2L);
        when(challenger.getUsername()).thenReturn("challenger");
        when(other.getId()).thenReturn(3L);
        when(other.getUsername()).thenReturn("other");
        var conversation = new Conversation(
                holder, Set.of(holder, challenger, other), "Paczka", "Korona grupy");
        ReflectionTestUtils.setField(conversation, "id", 7L);
        var older = new ChatMessage(conversation, holder, "Starsze");
        var newer = new ChatMessage(conversation, challenger, "Nowsze");
        ReflectionTestUtils.setField(older, "id", 11L);
        ReflectionTestUtils.setField(newer, "id", 12L);
        ReflectionTestUtils.setField(older, "sentAt", Instant.parse("2026-01-01T10:00:00Z"));
        ReflectionTestUtils.setField(newer, "sentAt", Instant.parse("2026-01-01T10:01:00Z"));
        var reactions = List.of(
                new ChatMessageReaction(older, challenger, "👍"),
                new ChatMessageReaction(newer, holder, "👍"));
        when(conversations.findById(7L)).thenReturn(Optional.of(conversation));
        when(messages.findById(12L)).thenReturn(Optional.of(newer));
        when(messages.findByConversation(conversation)).thenReturn(List.of(older, newer));
        when(messageReactions.findByMessageAndUser(newer, holder)).thenReturn(Optional.empty());
        when(messageReactions.findByMessage_IdOrderByIdAsc(12L)).thenReturn(List.of(reactions.get(1)));
        when(messageReactions.findByMessage_IdIn(List.of(11L, 12L))).thenReturn(reactions);

        service.toggleReaction(7L, 12L, "👍", holder);

        assertEquals("challenger", conversation.getCrownHolder().getUsername());
        verify(notifications).notifyCrownTransfer(holder, challenger, 7L);
    }
}
