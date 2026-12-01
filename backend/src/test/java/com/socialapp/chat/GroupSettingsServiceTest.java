package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GroupSettingsServiceTest {
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final GroupChangeProposalRepository proposals = mock(GroupChangeProposalRepository.class);
    private final GroupChangeVoteRepository votes = mock(GroupChangeVoteRepository.class);
    private final GroupNicknameRepository nicknames = mock(GroupNicknameRepository.class);
    private final ChatImageStorageService images = mock(ChatImageStorageService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final GroupCardService cards = mock(GroupCardService.class);
    private final GroupSettingsService service =
            new GroupSettingsService(conversations, proposals, votes, nicknames, images, users, cards);

    @Test
    void firstPeerApprovalAppliesNicknameProposal() throws Exception {
        var proposer = user(1L);
        var approver = user(2L);
        var other = user(3L);
        var conversation = new Conversation(
                proposer, Set.of(proposer, approver, other), "Paczka", "Korona");
        ReflectionTestUtils.setField(conversation, "id", 7L);
        var proposal = new GroupChangeProposal(
                conversation, proposer, proposer, GroupChangeProposal.Type.NICKNAME, "Mistrz");
        when(conversations.findLockedById(7L)).thenReturn(Optional.of(conversation));
        when(proposals.findById(10L)).thenReturn(Optional.of(proposal));
        when(votes.findByProposalAndUser(proposal, approver)).thenReturn(Optional.empty());
        var approval = new GroupChangeVote(proposal, approver, true);
        when(votes.save(any(GroupChangeVote.class))).thenReturn(approval);
        when(votes.findByProposal(proposal)).thenReturn(List.of(approval));
        when(nicknames.findByConversationAndUser(conversation, proposer)).thenReturn(Optional.empty());
        when(nicknames.save(any(GroupNickname.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.vote(7L, 10L, true, approver);

        verify(nicknames).save(any(GroupNickname.class));
        verify(proposals).save(proposal);
        assertEquals(GroupChangeProposal.Status.APPROVED, proposal.getStatus());
    }

    @Test
    void proposerCannotApproveOwnProposal() {
        var proposer = user(1L);
        var approver = user(2L);
        var other = user(3L);
        var conversation = new Conversation(
                proposer, Set.of(proposer, approver, other), "Paczka", "Korona");
        ReflectionTestUtils.setField(conversation, "id", 7L);
        var proposal = new GroupChangeProposal(
                conversation, proposer, null, GroupChangeProposal.Type.GROUP_NAME, "Nowa nazwa");
        when(conversations.findLockedById(7L)).thenReturn(Optional.of(conversation));
        when(proposals.findById(10L)).thenReturn(Optional.of(proposal));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.vote(7L, 10L, true, proposer));
        verify(votes, never()).save(any(GroupChangeVote.class));
    }

    @Test
    void requiresHalfOfOtherParticipantsForApproval() throws Exception {
        var proposer = user(1L);
        var first = user(2L);
        var second = user(3L);
        var fourth = user(4L);
        var conversation = new Conversation(
                proposer, Set.of(proposer, first, second, fourth), "Paczka", "Korona");
        ReflectionTestUtils.setField(conversation, "id", 7L);
        var proposal = new GroupChangeProposal(
                conversation, proposer, proposer, GroupChangeProposal.Type.NICKNAME, "Mistrz");
        var approvals = new ArrayList<GroupChangeVote>();
        when(conversations.findLockedById(7L)).thenReturn(Optional.of(conversation));
        when(proposals.findById(10L)).thenReturn(Optional.of(proposal));
        when(votes.findByProposalAndUser(proposal, first)).thenReturn(Optional.empty());
        when(votes.findByProposalAndUser(proposal, second)).thenReturn(Optional.empty());
        when(votes.findByProposal(proposal)).thenAnswer(invocation -> List.copyOf(approvals));
        when(votes.save(any(GroupChangeVote.class))).thenAnswer(invocation -> {
            var vote = invocation.getArgument(0, GroupChangeVote.class);
            approvals.add(vote);
            return vote;
        });

        service.vote(7L, 10L, true, first);
        assertEquals(GroupChangeProposal.Status.PENDING, proposal.getStatus());

        service.vote(7L, 10L, true, second);
        assertEquals(GroupChangeProposal.Status.APPROVED, proposal.getStatus());
    }

    private UserAccount user(Long id) {
        var user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getUsername()).thenReturn("user" + id);
        return user;
    }
}
