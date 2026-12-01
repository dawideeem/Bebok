package com.socialapp.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface GroupCardRepository extends JpaRepository<GroupCard, Long> {
    List<GroupCard> findByConversationIdAndRecipientIdAndCreatedAtAfter(
            Long conversationId, Long recipientId, Instant cutoff);
    void deleteByCreatedAtBefore(Instant cutoff);
    void deleteByRecipientIdOrIssuerId(Long recipientId, Long issuerId);
    void deleteByConversationIdIn(List<Long> conversationIds);
}
