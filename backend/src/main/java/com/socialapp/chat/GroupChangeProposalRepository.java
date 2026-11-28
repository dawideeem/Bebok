package com.socialapp.chat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupChangeProposalRepository extends JpaRepository<GroupChangeProposal, Long> {
    List<GroupChangeProposal> findByConversationAndStatusOrderByCreatedAtDesc(
            Conversation conversation, GroupChangeProposal.Status status);
}
