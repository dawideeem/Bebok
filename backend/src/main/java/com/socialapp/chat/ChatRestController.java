package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/chats")
public class ChatRestController {
    private final ChatService chats;
    private final SimpMessagingTemplate messaging;

    public ChatRestController(ChatService chats, SimpMessagingTemplate messaging) {
        this.chats = chats;
        this.messaging = messaging;
    }

    @GetMapping
    public List<ConversationView> conversations(@AuthenticationPrincipal UserAccount user) {
        return chats.listConversations(user);
    }

    @PostMapping("/{username}")
    public ConversationView open(@PathVariable String username, @AuthenticationPrincipal UserAccount user) {
        return chats.openConversation(username, user);
    }

    @PostMapping("/groups")
    public ConversationView createGroup(@Valid @RequestBody CreateGroupChatRequest request,
                                        @AuthenticationPrincipal UserAccount user) {
        return chats.createGroup(request, user);
    }

    @GetMapping("/{conversationId}/messages")
    public MessageHistoryPage messages(@PathVariable Long conversationId,
                                       @RequestParam(required = false) Long beforeMessageId,
                                       @AuthenticationPrincipal UserAccount user) {
        return chats.history(conversationId, beforeMessageId, user);
    }

    @GetMapping("/{conversationId}/messages/search")
    public MessageSearchPage search(@PathVariable Long conversationId,
                                    @RequestParam(defaultValue = "") String search,
                                    @RequestParam(defaultValue = "false") boolean photosOnly,
                                    @RequestParam(required = false) Long beforeMessageId,
                                    @AuthenticationPrincipal UserAccount user) {
        return chats.search(conversationId, search, photosOnly, beforeMessageId, user);
    }

    @PostMapping(value = "/{conversationId}/messages/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MessageView sendImage(@PathVariable Long conversationId,
                                 @RequestParam("image") MultipartFile image,
                                 @RequestParam(value = "content", required = false) String content,
                                 @RequestParam(value = "scratchCovered", defaultValue = "false") boolean scratchCovered,
                                 @RequestParam(value = "anonymous", defaultValue = "false") boolean anonymous,
                                 @RequestParam(value = "replyToId", required = false) Long replyToId,
                                 @AuthenticationPrincipal UserAccount user) throws IOException {
        var message = chats.sendImage(conversationId, content, image, user, scratchCovered, anonymous, replyToId);
        for (var username : chats.participantUsernames(conversationId, user)) {
            messaging.convertAndSendToUser(username, "/queue/messages", message);
        }
        return message;
    }

    @PostMapping(value = "/{conversationId}/messages/audio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MessageView sendAudio(@PathVariable Long conversationId,
                                 @RequestParam("audio") MultipartFile audio,
                                 @RequestParam(value = "replyToId", required = false) Long replyToId,
                                 @AuthenticationPrincipal UserAccount user) throws IOException {
        var message = chats.sendAudio(conversationId, audio, user, replyToId);
        for (var username : chats.participantUsernames(conversationId, user)) {
            messaging.convertAndSendToUser(username, "/queue/messages", message);
        }
        return message;
    }

    @GetMapping("/{conversationId}/messages/{messageId}/image")
    public ResponseEntity<FileSystemResource> image(@PathVariable Long conversationId,
                                                    @PathVariable Long messageId,
                                                    @AuthenticationPrincipal UserAccount user) {
        var imagePath = chats.resolveImage(conversationId, messageId, user);
        var contentType = imagePath.getFileName().toString().toLowerCase().endsWith(".png")
                ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(contentType)
                .cacheControl(CacheControl.noCache())
                .body(new FileSystemResource(imagePath));
    }

    @GetMapping("/{conversationId}/messages/{messageId}/audio")
    public ResponseEntity<FileSystemResource> audio(@PathVariable Long conversationId,
                                                    @PathVariable Long messageId,
                                                    @AuthenticationPrincipal UserAccount user) {
        var audioPath = chats.resolveAudio(conversationId, messageId, user);
        var filename = audioPath.getFileName().toString().toLowerCase();
        var contentType = filename.endsWith(".webm")
                ? MediaType.parseMediaType("audio/webm")
                : filename.endsWith(".ogg")
                ? MediaType.parseMediaType("audio/ogg")
                : MediaType.parseMediaType("audio/mp4");
        return ResponseEntity.ok()
                .contentType(contentType)
                .cacheControl(CacheControl.noCache())
                .body(new FileSystemResource(audioPath));
    }

    @PostMapping("/{conversationId}/read")
    public List<MessageView> markDisplayed(@PathVariable Long conversationId,
                                           @AuthenticationPrincipal UserAccount user) {
        var updatedMessages = chats.markDisplayed(conversationId, user);
        var participants = chats.participantUsernames(conversationId, user);
        for (var message : updatedMessages) {
            for (var username : participants) {
                messaging.convertAndSendToUser(username, "/queue/messages", message);
            }
        }
        return updatedMessages;
    }

    @PostMapping("/{conversationId}/messages/{messageId}/reactions")
    public MessageView toggleReaction(@PathVariable Long conversationId, @PathVariable Long messageId,
                                      @Valid @RequestBody ToggleMessageReactionRequest request,
                                      @AuthenticationPrincipal UserAccount user) {
        var updatedMessage = chats.toggleReaction(conversationId, messageId, request.emoji(), user);
        for (var username : chats.participantUsernames(conversationId, user)) {
            messaging.convertAndSendToUser(username, "/queue/messages", updatedMessage);
        }
        return updatedMessage;
    }
}
