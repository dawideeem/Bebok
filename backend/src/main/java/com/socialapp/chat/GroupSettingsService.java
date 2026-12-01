package com.socialapp.chat;

import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import com.socialapp.user.UserRepository;

@Service
public class GroupSettingsService {
    private final ConversationRepository conversations;
    private final GroupChangeProposalRepository proposals;
    private final GroupChangeVoteRepository votes;
    private final GroupNicknameRepository nicknames;
    private final ChatImageStorageService images;
    private final UserRepository users;
    private final GroupCardService cards;

    public GroupSettingsService(
            ConversationRepository conversations,
            GroupChangeProposalRepository proposals,
            GroupChangeVoteRepository votes,
            GroupNicknameRepository nicknames,
            ChatImageStorageService images,
            UserRepository users,
            GroupCardService cards) {
        this.conversations = conversations;
        this.proposals = proposals;
        this.votes = votes;
        this.nicknames = nicknames;
        this.images = images;
        this.users = users;
        this.cards = cards;
    }

    @Transactional
    public GroupChangeProposal create(
            Long conversationId, GroupChangeProposal.Type type, Long targetUserId,
            String value, UserAccount user) {
        var conversation = requireLockedGroup(conversationId, user);
        if (type == GroupChangeProposal.Type.GROUP_PHOTO) {
            throw new IllegalArgumentException("Zdjęcie grupy wymaga przesłania pliku");
        }
        ensureNoPendingProposal(conversation, user, type);
        var normalized = type == GroupChangeProposal.Type.YELLOW_CARD ? "Żółta kartka" : normalize(type, value);
        UserAccount target = null;
        if (type == GroupChangeProposal.Type.NICKNAME || type == GroupChangeProposal.Type.YELLOW_CARD) {
            if (targetUserId == null) {
                throw new IllegalArgumentException("Wybierz osobę, której dotyczy propozycja");
            }
            target = users.findById(targetUserId)
                    .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
            if (!conversation.includes(target)) {
                throw new IllegalArgumentException("Wybrana osoba nie należy do tej grupy");
            }
            if (type == GroupChangeProposal.Type.YELLOW_CARD) {
                cards.validateProposal(conversationId, targetUserId, user);
            }
            ensureNoPendingProposal(conversation, user, type, target.getId());
        }
        return proposals.save(new GroupChangeProposal(conversation, user, target, type, normalized));
    }

    @Transactional
    public GroupChangeProposal createPhoto(Long conversationId, MultipartFile image, UserAccount user)
            throws IOException {
        var conversation = requireGroup(conversationId, user);
        ensureNoPendingProposal(
                conversation, user, GroupChangeProposal.Type.GROUP_PHOTO);
        var stored = images.store(image);
        return proposals.save(new GroupChangeProposal(
                conversation, user, null, GroupChangeProposal.Type.GROUP_PHOTO, stored));
    }

    @Transactional(readOnly = true)
    public List<GroupChangeProposalView> list(Long conversationId, UserAccount user) {
        var conversation = requireGroup(conversationId, user);
        return proposals.findByConversationAndStatusOrderByCreatedAtDesc(
                        conversation, GroupChangeProposal.Status.PENDING).stream()
                .map(proposal -> view(proposal, user))
                .toList();
    }

    @Transactional
    public GroupChangeProposal vote(Long conversationId, Long proposalId, boolean approved, UserAccount user)
            throws IOException {
        var conversation = requireLockedGroup(conversationId, user);
        var proposal = proposals.findById(proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono propozycji"));
        if (!proposal.getConversation().getId().equals(conversationId) || !proposal.isPending()) {
            throw new IllegalArgumentException("Propozycja nie jest już aktywna");
        }
        if (proposal.getProposer().getId().equals(user.getId())) {
            throw new IllegalArgumentException("Nie możesz głosować nad własną propozycją");
        }
        if (votes.findByProposalAndUser(proposal, user).isPresent()) {
            throw new IllegalArgumentException("Twój głos został już zapisany");
        }
        votes.save(new GroupChangeVote(proposal, user, approved));
        if (approved) {
            var eligibleVoters = conversation.getParticipants().size() - 1;
            var requiredApprovals = (int) Math.ceil(eligibleVoters / 2.0);
            var approvals = votes.findByProposal(proposal).stream()
                    .filter(GroupChangeVote::isApproved)
                    .count();
            if (approvals >= requiredApprovals) {
                apply(proposal);
                proposal.approve(Instant.now());
                proposals.save(proposal);
            }
        }
        return proposal;
    }

    @Transactional(readOnly = true)
    public GroupChangeProposalView view(Long proposalId, UserAccount user) {
        var proposal = proposals.findById(proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono propozycji"));
        requireGroup(proposal.getConversation().getId(), user);
        return view(proposal, user);
    }

    @Transactional(readOnly = true)
    public Path resolvePhoto(Long conversationId, Long proposalId, UserAccount user) {
        requireGroup(conversationId, user);
        var proposal = proposals.findById(proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono propozycji"));
        if (!proposal.getConversation().getId().equals(conversationId)
                || proposal.getType() != GroupChangeProposal.Type.GROUP_PHOTO) {
            throw new IllegalArgumentException("Nie znaleziono zdjęcia propozycji");
        }
        return images.resolve(proposal.getProposedValue());
    }

    private void apply(GroupChangeProposal proposal) throws IOException {
        var conversation = proposal.getConversation();
        var value = proposal.getProposedValue();
        switch (proposal.getType()) {
            case NICKNAME -> {
                if (proposal.getTargetUser() == null) {
                    throw new IllegalArgumentException("Brakuje osoby docelowej pseudonimu");
                }
                var nickname = nicknames
                        .findByConversationAndUser(conversation, proposal.getTargetUser())
                        .orElseGet(() -> new GroupNickname(conversation, proposal.getTargetUser(), value));
                nickname.setNickname(value);
                nicknames.save(nickname);
            }
            case GROUP_NAME -> conversation.setName(value);
            case CROWN_TITLE -> conversation.setCrownTitle(value);
            case YELLOW_CARD -> {
                if (proposal.getTargetUser() == null) {
                    throw new IllegalArgumentException("Brakuje osoby docelowej kartki");
                }
                cards.give(conversation.getId(), proposal.getTargetUser().getId(), proposal.getProposer());
            }
            case GROUP_PHOTO -> {
                var previous = conversation.getGroupPhotoPath();
                conversation.setGroupPhotoPath(value);
                if (previous != null && !previous.equals(value)) {
                    images.delete(previous);
                }
            }
        }
        conversations.save(conversation);
    }

    private Conversation requireGroup(Long conversationId, UserAccount user) {
        var conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono rozmowy"));
        return requireGroup(conversation, user);
    }

    private Conversation requireLockedGroup(Long conversationId, UserAccount user) {
        var conversation = conversations.findLockedById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono rozmowy"));
        return requireGroup(conversation, user);
    }

    private Conversation requireGroup(Conversation conversation, UserAccount user) {
        if (!conversation.isGroup() || !conversation.includes(user)) {
            throw new IllegalArgumentException("Ustawienia są dostępne tylko dla uczestników grupy");
        }
        return conversation;
    }

    private void ensureNoPendingProposal(
            Conversation conversation, UserAccount user, GroupChangeProposal.Type type) {
        var exists = proposals.findByConversationAndStatusOrderByCreatedAtDesc(
                        conversation, GroupChangeProposal.Status.PENDING).stream()
                .anyMatch(proposal -> proposal.getType() == type
                                && proposal.getProposer().getId().equals(user.getId())
                                && type != GroupChangeProposal.Type.NICKNAME
                                && type != GroupChangeProposal.Type.YELLOW_CARD);
        if (exists) {
            throw new IllegalArgumentException("Masz już aktywną propozycję tego typu");
        }
    }

    private void ensureNoPendingProposal(
            Conversation conversation, UserAccount user, GroupChangeProposal.Type type, Long targetUserId) {
        var exists = proposals.findByConversationAndStatusOrderByCreatedAtDesc(
                        conversation, GroupChangeProposal.Status.PENDING).stream()
                .anyMatch(proposal -> proposal.getType() == type
                        && proposal.getProposer().getId().equals(user.getId())
                        && proposal.getTargetUser() != null
                        && proposal.getTargetUser().getId().equals(targetUserId));
        if (exists) {
            throw new IllegalArgumentException("Masz już aktywną propozycję dla tej osoby");
        }
    }

    private String normalize(GroupChangeProposal.Type type, String value) {
        var normalized = value == null ? "" : value.trim();
        var limit = type == GroupChangeProposal.Type.NICKNAME ? 30 : 60;
        if (normalized.isEmpty() || normalized.length() > limit) {
            throw new IllegalArgumentException("Proponowana wartość ma nieprawidłową długość");
        }
        return normalized;
    }

    private GroupChangeProposalView view(GroupChangeProposal proposal, UserAccount viewer) {
        var proposalVotes = votes.findByProposal(proposal);
        var ownVote = votes.findByProposalAndUser(proposal, viewer)
                .map(GroupChangeVote::isApproved)
                .orElse(null);
        var photoUrl = proposal.getType() == GroupChangeProposal.Type.GROUP_PHOTO
                ? "/api/chats/" + proposal.getConversation().getId()
                + "/settings/proposals/" + proposal.getId() + "/photo"
                : null;
        var proposer = PublicProfile.from(proposal.getProposer());
        var nickname = nicknames.findByConversationAndUser(
                proposal.getConversation(), proposal.getProposer());
        if (nickname.isPresent()) {
            proposer = proposer.withDisplayName(nickname.get().getNickname());
        }
        return new GroupChangeProposalView(
                proposal.getId(),
                proposal.getType().name(),
                proposal.getStatus().name(),
                proposal.getType() == GroupChangeProposal.Type.GROUP_PHOTO
                        ? "Nowe zdjęcie grupy"
                        : proposal.getProposedValue(),
                photoUrl,
                proposer,
                proposal.getTargetUser() == null
                        ? null
                        : PublicProfile.from(proposal.getTargetUser()),
                proposal.getCreatedAt(),
                proposalVotes.stream().filter(GroupChangeVote::isApproved).count(),
                proposalVotes.stream().filter(vote -> !vote.isApproved()).count(),
                ownVote);
    }
}
