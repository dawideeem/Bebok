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

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    private final ChatService service = new ChatService(
            conversations, messages, messageReactions, readReceipts,
            friendships, users, notifications, images, audio, presence);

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

        verify(notifications).notifyNewMessage(sender, recipient, 7L, "Hello!");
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

        verify(notifications, never()).notifyNewMessage(any(), any(), any(), any());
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
        verify(notifications).notifyNewMessage(sender, recipient, 7L, "Caption");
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
        verify(notifications).notifyNewMessage(sender, recipient, 7L, "🎤 Głosówka");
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

        verify(notifications).notifyNewMessage(sender, participant, 7L, "Hello group!");
        verify(notifications).notifyNewMessage(sender, anotherParticipant, 7L, "Hello group!");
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
}
