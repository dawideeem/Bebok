package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GroupCardServiceTest {
    @Test
    void escalatesCardsEnforcesCooldownAndBlocksMessages() {
        var conversations = mock(ConversationRepository.class);
        var repository = mock(GroupCardRepository.class);
        var service = new GroupCardService(conversations, repository);
        var members = new ArrayList<UserAccount>();
        for (long id = 1; id <= 4; id++) {
            var user = mock(UserAccount.class);
            when(user.getId()).thenReturn(id);
            members.add(user);
        }
        var group = mock(Conversation.class);
        when(group.getId()).thenReturn(10L);
        when(group.isGroup()).thenReturn(true);
        when(group.getParticipants()).thenReturn(members);
        when(group.includes(any())).thenAnswer(call -> members.contains(call.getArgument(0)));
        when(conversations.findLockedById(10L)).thenReturn(Optional.of(group));
        var saved = new ArrayList<GroupCard>();
        when(repository.findByConversationIdAndRecipientIdAndCreatedAtAfter(eq(10L), eq(1L), any()))
                .thenAnswer(call -> saved.stream()
                        .filter(card -> card.getCreatedAt().isAfter(call.getArgument(2))).toList());
        when(repository.save(any(GroupCard.class))).thenAnswer(call -> {
            GroupCard card = call.getArgument(0);
            saved.add(card);
            return card;
        });

        var first = service.give(10L, 1L, members.get(1));
        assertEquals(1, first.yellowCards());
        assertEquals(0, first.redCards());
        assertTrue(Duration.between(Instant.now(), first.blockedUntil()).toSeconds() >= 299);
        assertThrows(IllegalArgumentException.class, () -> service.give(10L, 1L, members.get(1)));
        assertThrows(IllegalArgumentException.class, () -> service.give(10L, 1L, members.get(0)));
        assertThrows(IllegalArgumentException.class, () -> service.ensureCanSend(group, members.get(0)));

        service.give(10L, 1L, members.get(2));
        var red = service.give(10L, 1L, members.get(3));
        assertEquals(0, red.yellowCards());
        assertEquals(1, red.redCards());
        assertTrue(Duration.between(Instant.now(), red.blockedUntil()).toSeconds() >= 3599);

        saved.forEach(card -> ReflectionTestUtils.setField(
                card, "createdAt", Instant.now().minus(Duration.ofHours(25))));
        service.give(10L, 1L, members.get(1));
        service.give(10L, 1L, members.get(2));
        var secondRed = service.give(10L, 1L, members.get(3));
        assertEquals(2, secondRed.redCards());
        assertEquals(0, secondRed.yellowCards());
        assertTrue(Duration.between(Instant.now(), secondRed.blockedUntil()).toSeconds() >= 86399);
    }

    @Test
    void rejectsNonMembersAndIndividualConversations() {
        var conversations = mock(ConversationRepository.class);
        var service = new GroupCardService(conversations, mock(GroupCardRepository.class));
        var user = mock(UserAccount.class);
        var group = mock(Conversation.class);
        when(conversations.findLockedById(1L)).thenReturn(Optional.of(group));
        assertThrows(IllegalArgumentException.class, () -> service.give(1L, 2L, user));
        when(group.isGroup()).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.give(1L, 2L, user));
    }

    @Test
    void ignoresCardsAfterThirtyDaysAndDoesNotBlockPrivateChats() {
        var conversations = mock(ConversationRepository.class);
        var repository = mock(GroupCardRepository.class);
        var service = new GroupCardService(conversations, repository);
        var user = mock(UserAccount.class);
        when(user.getId()).thenReturn(1L);
        var group = mock(Conversation.class);
        when(group.getId()).thenReturn(5L);
        when(group.isGroup()).thenReturn(true);
        when(group.includes(user)).thenReturn(true);
        when(group.getParticipants()).thenReturn(List.of(user));
        when(conversations.findById(5L)).thenReturn(Optional.of(group));
        var expired = new GroupCard(5L, 1L, 2L, Instant.now().minus(Duration.ofDays(31)),
                Instant.now().plus(Duration.ofHours(1)), false);
        when(repository.findByConversationIdAndRecipientIdAndCreatedAtAfter(eq(5L), eq(1L), any()))
                .thenAnswer(call -> expired.getCreatedAt().isAfter(call.getArgument(2))
                        ? List.of(expired) : List.of());
        var status = service.statuses(5L, user).getFirst();
        assertEquals(0, status.yellowCards());
        assertNull(status.blockedUntil());
        var privateChat = mock(Conversation.class);
        assertDoesNotThrow(() -> service.ensureCanSend(privateChat, user));
    }
}
