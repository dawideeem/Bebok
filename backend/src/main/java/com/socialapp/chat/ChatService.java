package com.socialapp.chat;

import com.socialapp.friends.Friendship;
import com.socialapp.friends.FriendshipRepository;
import com.socialapp.notifications.UserNotificationService;
import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import com.socialapp.user.UserPresenceService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class ChatService {
    private static final int HISTORY_PAGE_SIZE = 20;
    private static final Set<String> SUPPORTED_REACTIONS = Set.of(
            "😀", "😃", "😄", "😂", "🥰", "😍", "😉", "🤔", "😢",
            "😡", "😮", "👍", "👎", "🙌", "🙏", "❤️", "🎉", "🚀");

    private final ConversationRepository conversations;
    private final ChatMessageRepository messages;
    private final ChatMessageReactionRepository messageReactions;
    private final ChatMessageReadReceiptRepository readReceipts;
    private final FriendshipRepository friendships;
    private final UserRepository users;
    private final UserNotificationService notifications;
    private final ChatImageStorageService images;
    private final ChatAudioStorageService audio;
    private final UserPresenceService presence;

    public ChatService(ConversationRepository conversations, ChatMessageRepository messages,
                       ChatMessageReactionRepository messageReactions,
                       ChatMessageReadReceiptRepository readReceipts,
                       FriendshipRepository friendships, UserRepository users, UserNotificationService notifications,
                       ChatImageStorageService images, ChatAudioStorageService audio, UserPresenceService presence) {
        this.conversations = conversations;
        this.messages = messages;
        this.messageReactions = messageReactions;
        this.readReceipts = readReceipts;
        this.friendships = friendships;
        this.users = users;
        this.notifications = notifications;
        this.images = images;
        this.audio = audio;
        this.presence = presence;
    }

    @Transactional
    public ConversationView openConversation(String username, UserAccount currentUser) {
        var friend = users.findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
        ensureFriends(currentUser, friend);
        var first = currentUser.getId() < friend.getId() ? currentUser : friend;
        var second = first == currentUser ? friend : currentUser;
        var conversation = conversations.findByFirstUserAndSecondUser(first, second)
                .orElseGet(() -> conversations.save(new Conversation(first, second)));
        return toView(conversation, currentUser);
    }

    @Transactional
    public ConversationView createGroup(CreateGroupChatRequest request, UserAccount currentUser) {
        var memberIds = new LinkedHashSet<>(request.memberIds());
        if (memberIds.size() != request.memberIds().size()) {
            throw new IllegalArgumentException("Ta sama osoba została wybrana więcej niż raz");
        }

        var participants = new LinkedHashSet<UserAccount>();
        participants.add(currentUser);
        for (var memberId : memberIds) {
            var friend = users.findById(memberId)
                    .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wybranej osoby"));
            if (friend.getId().equals(currentUser.getId())) {
                throw new IllegalArgumentException("Nie możesz dodać siebie do listy znajomych grupy");
            }
            ensureFriends(currentUser, friend);
            participants.add(friend);
        }
        if (participants.size() < 3) {
            throw new IllegalArgumentException("Wybierz co najmniej dwie osoby do rozmowy grupowej");
        }

        var name = request.name() == null ? "" : request.name().trim();
        if (name.length() > 60) {
            throw new IllegalArgumentException("Nazwa grupy może mieć maksymalnie 60 znaków");
        }
        var conversation = conversations.save(new Conversation(
                currentUser, participants, name.isEmpty() ? null : name));
        return toView(conversation, currentUser);
    }

    @Transactional(readOnly = true)
    public List<ConversationView> listConversations(UserAccount currentUser) {
        return conversations.findForUser(currentUser).stream()
                .map(conversation -> toView(conversation, currentUser))
                .sorted(Comparator.comparing(ConversationView::updatedAt)
                        .thenComparing(ConversationView::id)
                        .reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public MessageHistoryPage history(Long conversationId, Long beforeMessageId, UserAccount currentUser) {
        var conversation = requireConversation(conversationId, currentUser);
        var pageable = PageRequest.of(0, HISTORY_PAGE_SIZE + 1);
        var page = beforeMessageId == null
                ? messages.findByConversationOrderByIdDesc(conversation, pageable)
                : messages.findByIdAndConversation(beforeMessageId, conversation)
                .map(before -> messages.findByConversationAndIdLessThanOrderByIdDesc(
                        conversation, before.getId(), pageable))
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wiadomości w tej rozmowie"));
        var hasMore = page.size() > HISTORY_PAGE_SIZE;
        var visiblePage = hasMore ? page.subList(0, HISTORY_PAGE_SIZE) : page;
        var reactionGroups = visiblePage.isEmpty()
                ? Map.<Long, List<ChatMessageReaction>>of()
                : messageReactions.findByMessage_IdIn(
                        visiblePage.stream().map(ChatMessage::getId).toList()).stream()
                .collect(Collectors.groupingBy(reaction -> reaction.getMessage().getId()));
        var readersByMessage = readerViewsByMessageIds(
                visiblePage.stream().map(ChatMessage::getId).toList());
        var views = visiblePage.reversed().stream()
                .map(message -> MessageView.from(message,
                        reactionViews(reactionGroups.getOrDefault(message.getId(), List.of())),
                        readersByMessage.getOrDefault(message.getId(), List.of())))
                .toList();
        return new MessageHistoryPage(views, hasMore);
    }

    @Transactional
    public MessageView send(SendMessageRequest request, UserAccount sender) {
        var conversation = requireConversation(request.conversationId(), sender);
        ensureConversationFriends(conversation, sender);
        var content = request.content().trim();
        if (content.isEmpty()) {
            throw new IllegalArgumentException("Wiadomość nie może być pusta");
        }
        var message = messages.save(new ChatMessage(conversation, sender, content));
        notifyParticipants(conversation, sender, content);
        return MessageView.from(message, List.of());
    }

    @Transactional
    public MessageView sendImage(Long conversationId, String content, MultipartFile image, UserAccount sender)
            throws IOException {
        var conversation = requireConversation(conversationId, sender);
        ensureConversationFriends(conversation, sender);
        var messageContent = content == null ? "" : content.trim();
        if (messageContent.length() > 2000) {
            throw new IllegalArgumentException("Wiadomość może mieć maksymalnie 2000 znaków");
        }
        var imagePath = images.store(image);
        var message = messages.save(new ChatMessage(conversation, sender, messageContent, imagePath));
        notifyParticipants(conversation, sender, messageContent.isEmpty() ? "📷 Zdjęcie" : messageContent);
        return MessageView.from(message, List.of());
    }

    @Transactional
    public MessageView sendAudio(Long conversationId, MultipartFile audioFile, UserAccount sender)
            throws IOException {
        var conversation = requireConversation(conversationId, sender);
        ensureConversationFriends(conversation, sender);
        var audioPath = audio.store(audioFile);
        var message = messages.save(new ChatMessage(conversation, sender, "", null, audioPath));
        notifyParticipants(conversation, sender, "🎤 Głosówka");
        return MessageView.from(message, List.of());
    }

    @Transactional(readOnly = true)
    public Path resolveImage(Long conversationId, Long messageId, UserAccount user) {
        var conversation = requireConversation(conversationId, user);
        ensureConversationFriends(conversation, user);
        var message = messages.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wiadomości"));
        if (!message.getConversation().getId().equals(conversationId) || message.getImagePath() == null) {
            throw new IllegalArgumentException("Nie znaleziono zdjęcia");
        }
        return images.resolve(message.getImagePath());
    }

    @Transactional(readOnly = true)
    public Path resolveAudio(Long conversationId, Long messageId, UserAccount user) {
        var conversation = requireConversation(conversationId, user);
        ensureConversationFriends(conversation, user);
        var message = messages.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wiadomości"));
        if (!message.getConversation().getId().equals(conversationId) || message.getAudioPath() == null) {
            throw new IllegalArgumentException("Nie znaleziono głosówki");
        }
        return audio.resolve(message.getAudioPath());
    }

    @Transactional
    public MessageView toggleReaction(Long conversationId, Long messageId, String emoji, UserAccount user) {
        if (emoji == null || !SUPPORTED_REACTIONS.contains(emoji)) {
            throw new IllegalArgumentException("Ta reakcja nie jest obsługiwana");
        }
        var message = messages.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wiadomości"));
        if (!message.getConversation().getId().equals(conversationId)) {
            throw new IllegalArgumentException("Wiadomość nie należy do tej rozmowy");
        }
        var conversation = requireConversation(conversationId, user);
        ensureConversationFriends(conversation, user);

        var existing = messageReactions.findByMessageAndUser(message, user);
        if (existing.isPresent()) {
            var reaction = existing.get();
            if (reaction.getEmoji().equals(emoji)) {
                messageReactions.delete(reaction);
            } else {
                reaction.setEmoji(emoji);
                messageReactions.save(reaction);
            }
        } else {
            messageReactions.save(new ChatMessageReaction(message, user, emoji));
        }
        return MessageView.from(message, reactionViews(
                        messageReactions.findByMessage_IdOrderByIdAsc(messageId)),
                readerViewsByMessageIds(List.of(messageId)).getOrDefault(messageId, List.of()));
    }

    @Transactional
    public List<MessageView> markDisplayed(Long conversationId, UserAccount reader) {
        var conversation = requireConversation(conversationId, reader);
        ensureConversationFriends(conversation, reader);
        if (conversation.isGroup()) {
            return markGroupMessagesDisplayed(conversation, reader);
        }

        var unreadMessages = messages.findByConversationAndSenderNotAndDisplayedAtIsNullOrderBySentAtAsc(
                conversation, reader);
        if (unreadMessages.isEmpty()) {
            return List.of();
        }

        var displayedAt = Instant.now();
        unreadMessages.forEach(message -> message.markDisplayed(displayedAt));
        var reactionsByMessage = messageReactions.findByMessage_IdIn(
                        unreadMessages.stream().map(ChatMessage::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(reaction -> reaction.getMessage().getId()));
        return unreadMessages.stream()
                .map(message -> MessageView.from(message,
                        reactionViews(reactionsByMessage.getOrDefault(message.getId(), List.of()))))
                .toList();
    }

    private List<MessageView> markGroupMessagesDisplayed(Conversation conversation, UserAccount reader) {
        var incomingMessages = messages.findByConversationAndSenderNotOrderBySentAtAsc(conversation, reader);
        if (incomingMessages.isEmpty()) {
            return List.of();
        }

        var messageIds = incomingMessages.stream().map(ChatMessage::getId).toList();
        var alreadyReadIds = readReceipts.findByReaderAndMessage_IdIn(reader, messageIds).stream()
                .map(receipt -> receipt.getMessage().getId())
                .collect(Collectors.toSet());
        var messagesToMark = incomingMessages.stream()
                .filter(message -> !alreadyReadIds.contains(message.getId()))
                .toList();
        if (messagesToMark.isEmpty()) {
            return List.of();
        }

        var readAt = Instant.now();
        messagesToMark.stream()
                .filter(message -> message.getDisplayedAt() == null)
                .forEach(message -> message.markDisplayed(readAt));
        readReceipts.saveAll(messagesToMark.stream()
                .map(message -> new ChatMessageReadReceipt(message, reader, readAt))
                .toList());
        var updatedIds = messagesToMark.stream().map(ChatMessage::getId).toList();
        var reactionsByMessage = messageReactions.findByMessage_IdIn(updatedIds).stream()
                .collect(Collectors.groupingBy(reaction -> reaction.getMessage().getId()));
        var readersByMessage = readerViewsByMessageIds(updatedIds);
        return messagesToMark.stream()
                .map(message -> MessageView.from(message,
                        reactionViews(reactionsByMessage.getOrDefault(message.getId(), List.of())),
                        readersByMessage.getOrDefault(message.getId(), List.of())))
                .toList();
    }

    private Map<Long, List<MessageReaderView>> readerViewsByMessageIds(List<Long> messageIds) {
        if (messageIds.isEmpty()) {
            return Map.of();
        }
        return readReceipts.findByMessage_IdInOrderByReadAtAsc(messageIds).stream()
                .collect(Collectors.groupingBy(receipt -> receipt.getMessage().getId(),
                        Collectors.mapping(MessageReaderView::from, Collectors.toList())));
    }

    @Transactional(readOnly = true)
    public List<String> participantUsernames(Long conversationId, UserAccount user) {
        var conversation = requireConversation(conversationId, user);
        ensureConversationFriends(conversation, user);
        return conversation.getParticipants().stream().map(UserAccount::getUsername).toList();
    }

    @Transactional(readOnly = true)
    public void updateActiveConversation(Long conversationId, UserAccount user, String sessionId) {
        if (conversationId != null) {
            participantUsernames(conversationId, user);
        }
        presence.setActiveConversation(sessionId, user.getUsername(), conversationId);
    }

    private Conversation requireConversation(Long id, UserAccount currentUser) {
        var conversation = conversations.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono rozmowy"));
        if (!conversation.includes(currentUser)) {
            throw new IllegalArgumentException("Brak dostępu do tej rozmowy");
        }
        return conversation;
    }

    private void ensureFriends(UserAccount first, UserAccount second) {
        var accepted = friendships.findBetween(first, second).stream()
                .anyMatch(friendship -> friendship.getStatus() == Friendship.Status.ACCEPTED);
        if (!accepted) {
            throw new IllegalArgumentException("Rozmowa jest dostępna tylko dla zaakceptowanych znajomych");
        }
    }

    private void ensureConversationFriends(Conversation conversation, UserAccount user) {
        if (!conversation.isGroup()) {
            ensureFriends(user, conversation.otherUser(user));
        }
    }

    private void notifyParticipants(Conversation conversation, UserAccount sender, String content) {
        conversation.getParticipants().stream()
                .filter(participant -> !participant.getId().equals(sender.getId()))
                .filter(participant -> !presence.isViewingConversation(
                        participant.getUsername(), conversation.getId()))
                .forEach(participant -> notifications.notifyNewMessage(
                        sender, participant, conversation.getId(), content));
    }

    private List<MessageReactionView> reactionViews(List<ChatMessageReaction> reactions) {
        var usernamesByEmoji = new TreeMap<String, List<String>>();
        for (var reaction : reactions) {
            usernamesByEmoji.computeIfAbsent(reaction.getEmoji(), ignored -> new ArrayList<>())
                    .add(reaction.getUser().getUsername());
        }
        return usernamesByEmoji.entrySet().stream()
                .map(entry -> new MessageReactionView(entry.getKey(), entry.getValue().stream().sorted().toList()))
                .toList();
    }

    private ConversationView toView(Conversation conversation, UserAccount user) {
        var lastMessage = messages.findTop1ByConversationOrderByIdDesc(conversation).stream().findFirst();
        var participants = conversation.getParticipants().stream()
                .map(participant -> PublicProfile.from(
                        participant, presence.isOnline(participant.getUsername())))
                .toList();
        var friend = conversation.isGroup()
                ? null
                : participants.stream()
                .filter(participant -> !participant.username().equalsIgnoreCase(user.getUsername()))
                .findFirst()
                .orElseThrow();
        return new ConversationView(
                conversation.getId(),
                conversation.isGroup(),
                conversation.getName(),
                friend,
                participants,
                lastMessage.map(message -> {
                    if (!message.getContent().isEmpty()) {
                        return message.getContent();
                    }
                    if (message.getImagePath() != null) {
                        return "📷 Zdjęcie";
                    }
                    return message.getAudioPath() != null ? "🎤 Głosówka" : "";
                }).orElse(""),
                lastMessage.map(ChatMessage::getSentAt).orElse(conversation.getCreatedAt()));
    }
}
