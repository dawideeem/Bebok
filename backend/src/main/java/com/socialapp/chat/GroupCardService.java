package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
public class GroupCardService {
    private final ConversationRepository conversations;
    private final GroupCardRepository cards;

    public GroupCardService(ConversationRepository conversations, GroupCardRepository cards) {
        this.conversations = conversations;
        this.cards = cards;
    }

    @Scheduled(fixedDelay = 3600000)
    @Transactional
    public void deleteExpiredCards() {
        cards.deleteByCreatedAtBefore(Instant.now().minus(Duration.ofDays(30)));
    }

    @Transactional(readOnly = true)
    public List<GroupCardStatus> statuses(Long conversationId, UserAccount user) {
        var group = requireGroup(conversations.findById(conversationId).orElseThrow(
                () -> new IllegalArgumentException("Nie znaleziono rozmowy")), user);
        var now = Instant.now();
        return group.getParticipants().stream().map(member -> status(group.getId(), member.getId(), now)).toList();
    }

    @Transactional
    public void validateProposal(Long conversationId, Long recipientId, UserAccount issuer) {
        var group = requireGroup(conversations.findLockedById(conversationId).orElseThrow(
                () -> new IllegalArgumentException("Nie znaleziono rozmowy")), issuer);
        validateRecipient(group, recipientId, issuer, Instant.now());
    }

    @Transactional
    public GroupCardStatus give(Long conversationId, Long recipientId, UserAccount issuer) {
        var group = requireGroup(conversations.findLockedById(conversationId).orElseThrow(
                () -> new IllegalArgumentException("Nie znaleziono rozmowy")), issuer);
        var now = Instant.now();
        var existing = validateRecipient(group, recipientId, issuer, now);
        var yellows = existing.stream().filter(card -> !card.isConverted()).toList();
        var red = yellows.size() >= 2;
        var redCount = existing.stream().filter(GroupCard::isRed).count();
        if (red) {
            yellows.forEach(GroupCard::convert);
        }
        var duration = red ? (redCount % 2 == 1 ? Duration.ofDays(1) : Duration.ofHours(1))
                : Duration.ofMinutes(5);
        cards.save(new GroupCard(group.getId(), recipientId, issuer.getId(), now, now.plus(duration), red));
        cards.flush();
        return status(group.getId(), recipientId, now);
    }

    private List<GroupCard> validateRecipient(Conversation group, Long recipientId, UserAccount issuer, Instant now) {
        if (recipientId == null || recipientId.equals(issuer.getId()) ||
                group.getParticipants().stream().noneMatch(member -> member.getId().equals(recipientId))) {
            throw new IllegalArgumentException("Wybierz innego uczestnika grupy");
        }
        var existing = active(group.getId(), recipientId, now);
        if (existing.stream().anyMatch(card -> card.getIssuerId().equals(issuer.getId())
                && card.getCreatedAt().isAfter(now.minus(Duration.ofDays(1))))) {
            throw new IllegalArgumentException("Możesz dać tej osobie jedną kartkę na 24 godziny");
        }
        return existing;
    }

    public void ensureCanSend(Conversation group, UserAccount user) {
        if (!group.isGroup()) {
            return;
        }
        var locked = requireGroup(conversations.findLockedById(group.getId()).orElseThrow(
                () -> new IllegalArgumentException("Nie znaleziono rozmowy")), user);
        var now = Instant.now();
        var blockedUntil = status(locked.getId(), user.getId(), now).blockedUntil();
        if (blockedUntil != null && blockedUntil.isAfter(now)) {
            throw new GroupChatBlockedException(blockedUntil);
        }
    }

    private GroupCardStatus status(Long conversationId, Long userId, Instant now) {
        var existing = active(conversationId, userId, now);
        var blockedUntil = existing.stream().map(GroupCard::getBlockedUntil)
                .filter(until -> until.isAfter(now)).max(Comparator.naturalOrder()).orElse(null);
        return new GroupCardStatus(userId,
                (int) existing.stream().filter(card -> !card.isConverted()).count(),
                (int) existing.stream().filter(GroupCard::isRed).count(), blockedUntil);
    }

    private List<GroupCard> active(Long conversationId, Long userId, Instant now) {
        return cards.findByConversationIdAndRecipientIdAndCreatedAtAfter(
                conversationId, userId, now.minus(Duration.ofDays(30)));
    }

    private Conversation requireGroup(Conversation group, UserAccount user) {
        if (!group.isGroup() || !group.includes(user)) {
            throw new IllegalArgumentException("Kartki są dostępne tylko dla uczestników grupy");
        }
        return group;
    }
}
