package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chats/{conversationId}/settings")
public class GroupSettingsController {
    private final GroupSettingsService settings;
    private final ChatService chats;
    private final SimpMessagingTemplate messaging;
    private final GroupCardService cards;

    public GroupSettingsController(
            GroupSettingsService settings, ChatService chats, SimpMessagingTemplate messaging,
            GroupCardService cards) {
        this.settings = settings;
        this.chats = chats;
        this.messaging = messaging;
        this.cards = cards;
    }

    @GetMapping("/proposals")
    public List<GroupChangeProposalView> proposals(
            @PathVariable Long conversationId, @AuthenticationPrincipal UserAccount user) {
        return settings.list(conversationId, user);
    }

    @PostMapping("/proposals")
    public GroupChangeProposalView propose(
            @PathVariable Long conversationId,
            @Valid @RequestBody CreateGroupChangeRequest request,
            @AuthenticationPrincipal UserAccount user) {
        var proposal = settings.create(
                conversationId, request.type(), request.targetUserId(), request.value(), user);
        var view = settings.view(proposal.getId(), user);
        publish(conversationId, user, view);
        return view;
    }

    @PostMapping(value = "/proposals/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GroupChangeProposalView proposePhoto(
            @PathVariable Long conversationId,
            @RequestParam("image") MultipartFile image,
            @AuthenticationPrincipal UserAccount user) throws IOException {
        var proposal = settings.createPhoto(conversationId, image, user);
        var view = settings.view(proposal.getId(), user);
        publish(conversationId, user, view);
        return view;
    }

    @PostMapping("/proposals/{proposalId}/vote")
    public GroupChangeProposalView vote(
            @PathVariable Long conversationId,
            @PathVariable Long proposalId,
            @Valid @RequestBody VoteGroupChangeRequest request,
            @AuthenticationPrincipal UserAccount user) throws IOException {
        var proposal = settings.vote(conversationId, proposalId, request.approved(), user);
        var view = settings.view(proposal.getId(), user);
        if (proposal.getStatus() == GroupChangeProposal.Status.APPROVED
                && proposal.getType() == GroupChangeProposal.Type.YELLOW_CARD) {
            var status = cards.statuses(conversationId, user).stream()
                    .filter(card -> card.userId().equals(proposal.getTargetUser().getId()))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Nie znaleziono stanu kartki"));
            var event = Map.of("conversationId", conversationId, "status", status);
            chats.participantUsernames(conversationId, user).forEach(
                    username -> messaging.convertAndSendToUser(username, "/queue/group-cards", event));
        }
        publish(conversationId, user, view);
        return view;
    }

    @GetMapping("/proposals/{proposalId}/photo")
    public ResponseEntity<FileSystemResource> proposalPhoto(
            @PathVariable Long conversationId,
            @PathVariable Long proposalId,
            @AuthenticationPrincipal UserAccount user) {
        return imageResponse(settings.resolvePhoto(conversationId, proposalId, user));
    }

    @GetMapping("/photo")
    public ResponseEntity<FileSystemResource> groupPhoto(
            @PathVariable Long conversationId, @AuthenticationPrincipal UserAccount user) {
        var conversation = chats.viewConversation(conversationId, user);
        if (conversation.photoUrl() == null) {
            return ResponseEntity.notFound().build();
        }
        // Resolution is intentionally delegated to ChatService so membership remains enforced.
        return imageResponse(chats.resolveGroupPhoto(conversationId, user));
    }

    private ResponseEntity<FileSystemResource> imageResponse(Path path) {
        var png = path.getFileName().toString().toLowerCase().endsWith(".png");
        return ResponseEntity.ok()
                .contentType(png ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noCache())
                .body(new FileSystemResource(path));
    }

    private void publish(Long conversationId, UserAccount user, GroupChangeProposalView proposal) {
        var event = new GroupChangeEvent(proposal.withoutOwnVote(), conversationId);
        chats.participantUsernames(conversationId, user).forEach(
                username -> messaging.convertAndSendToUser(username, "/queue/group-settings", event));
    }
}
