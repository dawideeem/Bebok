package com.socialapp.chat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupChangeVoteRepository extends JpaRepository<GroupChangeVote, Long> {
    List<GroupChangeVote> findByProposal(GroupChangeProposal proposal);
    Optional<GroupChangeVote> findByProposalAndUser(
            GroupChangeProposal proposal, com.socialapp.user.UserAccount user);
}
