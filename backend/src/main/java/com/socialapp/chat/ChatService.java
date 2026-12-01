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
    private final GroupNicknameRepository groupNicknames;
    private final GroupCardService groupCards;

    public ChatService(ConversationRepository conversations, ChatMessageRepository messages,
                       ChatMessageReactionRepository messageReactions,
                       ChatMessageReadReceiptRepository readReceipts,
                       FriendshipRepository friendships, UserRepository users, UserNotificationService notifications,
                       ChatImageStorageService images, ChatAudioStorageService audio, UserPresenceService presence,
                       GroupNicknameRepository groupNicknames, GroupCardService groupCards) {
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
        this.groupNicknames = groupNicknames;
        this.groupCards = groupCards;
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
        var crownTitle = request.crownTitle() == null ? "" : request.crownTitle().trim();
        var conversation = conversations.save(new Conversation(
                currentUser, participants, name.isEmpty() ? null : name,
                crownTitle.isEmpty() ? "Korona grupy" : crownTitle));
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
    public ConversationView viewConversation(Long conversationId, UserAccount user) {
        return toView(requireConversation(conversationId, user), user);
    }

    @Transactional(readOnly = true)
    public Path resolveGroupPhoto(Long conversationId, UserAccount user) {
        var conversation = requireConversation(conversationId, user);
        if (!conversation.isGroup() || conversation.getGroupPhotoPath() == null) {
            throw new IllegalArgumentException("Nie znaleziono zdjęcia grupy");
        }
        return images.resolve(conversation.getGroupPhotoPath());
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

    @Transactional(readOnly = true)
    public MessageSearchPage search(Long conversationId, String search, boolean photosOnly,
                                    Long beforeMessageId, UserAccount currentUser) {
        var conversation = requireConversation(conversationId, currentUser);
        var term = search == null ? "" : search.trim();
        if (term.length() > 2000 || (term.isEmpty() && !photosOnly)) {
            throw new IllegalArgumentException("Wpisz szukaną treść lub wybierz zdjęcia");
        }
        if (beforeMessageId != null && beforeMessageId <= 0) {
            throw new IllegalArgumentException("Nieprawidłowy identyfikator wiadomości");
        }
        var page = messages.searchConversation(conversation, term, photosOnly,
                beforeMessageId == null ? Long.MAX_VALUE : beforeMessageId,
                PageRequest.of(0, HISTORY_PAGE_SIZE + 1));
        var hasMore = page.size() > HISTORY_PAGE_SIZE;
        var results = (hasMore ? page.subList(0, HISTORY_PAGE_SIZE) : page).stream()
                .map(MessageSearchPage.Result::from)
                .toList();
        return new MessageSearchPage(results, hasMore);
    }

    @Transactional
    public MessageView send(SendMessageRequest request, UserAccount sender) {
        var conversation = requireConversation(request.conversationId(), sender);
        ensureConversationFriends(conversation, sender);
        groupCards.ensureCanSend(conversation, sender);
        var content = request.content().trim();
        if (content.isEmpty()) {
            throw new IllegalArgumentException("Wiadomość nie może być pusta");
        }
        var anonymous = Boolean.TRUE.equals(request.anonymous());
        var scratchCovered = Boolean.TRUE.equals(request.scratchCovered());
        if (anonymous && !conversation.isGroup()) {
            throw new IllegalArgumentException("Anonimowe wiadomości są dostępne tylko w grupie");
        }
        var message = new ChatMessage(conversation, sender, content, null, null, anonymous, scratchCovered);
        message.setReplyTo(requireReply(conversation, request.replyToId()));
        message = messages.save(message);
        if (!anonymous) {
            notifyParticipants(conversation, sender, message.getId(), content);
        }
        return MessageView.from(message, List.of());
    }

    @Transactional
    public MessageView sendImage(Long conversationId, String content, MultipartFile image, UserAccount sender)
            throws IOException {
        return sendImage(conversationId, content, image, sender, false, false, null);
    }

    @Transactional
    public MessageView sendImage(Long conversationId, String content, MultipartFile image,
                                 UserAccount sender, boolean scratchCovered, boolean anonymous)
            throws IOException {
        return sendImage(conversationId, content, image, sender, scratchCovered, anonymous, null);
    }

    @Transactional
    public MessageView sendImage(Long conversationId, String content, MultipartFile image,
                                 UserAccount sender, boolean scratchCovered, boolean anonymous, Long replyToId)
            throws IOException {
        var conversation = requireConversation(conversationId, sender);
        ensureConversationFriends(conversation, sender);
        groupCards.ensureCanSend(conversation, sender);
        if (anonymous && !conversation.isGroup()) {
            throw new IllegalArgumentException("Anonimowe wiadomości są dostępne tylko w grupie");
        }
        var messageContent = content == null ? "" : content.trim();
        if (messageContent.length() > 2000) {
            throw new IllegalArgumentException("Wiadomość może mieć maksymalnie 2000 znaków");
        }
        var replyTo = requireReply(conversation, replyToId);
        var imagePath = images.store(image);
        var message = new ChatMessage(conversation, sender, messageContent, imagePath, null, anonymous, scratchCovered);
        message.setReplyTo(replyTo);
        message = messages.save(message);
        if (!anonymous) {
            notifyParticipants(
                    conversation, sender, message.getId(), messageContent.isEmpty() ? "📷 Zdjęcie" : messageContent);
        }
        return MessageView.from(message, List.of());
    }

    @Transactional
    public MessageView sendAudio(Long conversationId, MultipartFile audioFile, UserAccount sender)
            throws IOException {
        return sendAudio(conversationId, audioFile, sender, null);
    }

    @Transactional
    public MessageView sendAudio(Long conversationId, MultipartFile audioFile, UserAccount sender, Long replyToId)
            throws IOException {
        var conversation = requireConversation(conversationId, sender);
        ensureConversationFriends(conversation, sender);
        groupCards.ensureCanSend(conversation, sender);
        var replyTo = requireReply(conversation, replyToId);
        var audioPath = audio.store(audioFile);
        var message = new ChatMessage(conversation, sender, "", null, audioPath);
        message.setReplyTo(replyTo);
        message = messages.save(message);
        notifyParticipants(conversation, sender, message.getId(), "🎤 Głosówka");
        return MessageView.from(message, List.of());
    }

    private ChatMessage requireReply(Conversation conversation, Long replyToId) {
        if (replyToId == null) return null;
        return messages.findByIdAndConversation(replyToId, conversation)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wiadomości w tej rozmowie"));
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
        var updatedReactions = messageReactions.findByMessage_IdOrderByIdAsc(messageId);
        updateCrownFromReactions(conversation);
        return MessageView.from(message, reactionViews(updatedReactions),
                readerViewsByMessageIds(List.of(messageId)).getOrDefault(messageId, List.of()));
    }

    @Transactional
    public MessageView updateScratch(Long conversationId, Long messageId, String path, UserAccount user) {
        var conversation = requireConversation(conversationId, user);
        ensureConversationFriends(conversation, user);
        var message = messages.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wiadomości"));
        if (!message.getConversation().getId().equals(conversationId)
                || !message.isScratchCovered()
                || message.getSender().getId().equals(user.getId())) {
            throw new IllegalArgumentException("Tej wiadomości nie można teraz zdrapywać");
        }
        var normalizedPath = path.trim();
        if (normalizedPath.length() > 50_000
                || !normalizedPath.startsWith("[")
                || !normalizedPath.endsWith("]")) {
            throw new IllegalArgumentException("Nieprawidłowa ścieżka zdrapki");
        }
        message.updateScratchPath(normalizedPath);
        return MessageView.from(message, reactionViews(messageReactions.findByMessage_IdOrderByIdAsc(messageId)));
    }

    private void updateCrownFromReactions(Conversation conversation) {
        if (!conversation.isGroup()) {
            return;
        }
        var groupMessages = messages.findByConversation(conversation).stream()
                .filter(message -> !message.isAnonymous())
                .toList();
        if (groupMessages.isEmpty()) {
            return;
        }
        var reactionCounts = messageReactions.findByMessage_IdIn(
                        groupMessages.stream().map(ChatMessage::getId).toList()).stream()
                .filter(reaction -> !reaction.getUser().getId().equals(reaction.getMessage().getSender().getId()))
                .collect(Collectors.groupingBy(
                        reaction -> reaction.getMessage().getId(),
                        Collectors.mapping(
                                reaction -> reaction.getUser().getId(),
                                Collectors.toSet())));
        var winner = groupMessages.stream()
                .filter(message -> !reactionCounts.getOrDefault(message.getId(), Set.of()).isEmpty())
                .max(Comparator
                        .comparingLong((ChatMessage candidate) ->
                                reactionCounts.getOrDefault(candidate.getId(), Set.of()).size())
                        .thenComparing(ChatMessage::getSentAt)
                        .thenComparing(ChatMessage::getId))
                .orElse(null);
        if (winner == null
                || (conversation.getCrownHolder() != null
                && conversation.getCrownHolder().getId().equals(winner.getSender().getId()))) {
            return;
        }
        var previousHolder = conversation.getCrownHolder();
        conversation.transferCrown(winner.getSender());
        conversations.save(conversation);
        notifications.notifyCrownTransfer(previousHolder, winner.getSender(), conversation.getId());
    }

    @Transactional
    public List<MessageView> markDisplayed(Long conversationId, UserAccount reader) {
        var conversation = requireConversation(conversationId, reader);
        ensureConversationFriends(conversation, reader);
        if (conversation.isGroup()) {
            var displayed = markGroupMessagesDisplayed(conversation, reader);
            notifications.removeDisplayedMessageNotifications(
                    reader, conversationId, displayed.stream().map(MessageView::id).toList());
            return displayed;
        }

        var unreadMessages = messages.findByConversationAndSenderNotAndDisplayedAtIsNullOrderBySentAtAsc(
                conversation, reader);
        notifications.removeDisplayedMessageNotifications(
                reader, conversationId, unreadMessages.stream().map(ChatMessage::getId).toList());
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

    private void notifyParticipants(Conversation conversation, UserAccount sender, Long messageId, String content) {
        conversation.getParticipants().stream()
                .filter(participant -> !participant.getId().equals(sender.getId()))
                .filter(participant -> !presence.isViewingConversation(
                        participant.getUsername(), conversation.getId()))
                .forEach(participant -> notifications.notifyNewMessage(
                        sender, participant, conversation.getId(), messageId, content));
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
        var nicknames = groupNicknames.findByConversation(conversation).stream()
                .collect(Collectors.toMap(nickname -> nickname.getUser().getId(), GroupNickname::getNickname));
        var participants = conversation.getParticipants().stream()
                .map(participant -> {
                    var profile = PublicProfile.from(
                            participant, presence.isOnline(participant.getUsername()));
                    return conversation.isGroup() && nicknames.containsKey(participant.getId())
                            ? profile.withDisplayName(nicknames.get(participant.getId()))
                            : profile;
                })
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
                conversation.getGroupPhotoPath() == null
                        ? null
                        : "/api/chats/" + conversation.getId() + "/settings/photo",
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
                lastMessage.map(ChatMessage::getSentAt).orElse(conversation.getCreatedAt()),
                conversation.getCrownTitle(),
                conversation.getCrownHolder() == null
                        ? null
                        : PublicProfile.from(
                                conversation.getCrownHolder(),
                                presence.isOnline(conversation.getCrownHolder().getUsername())));
    }
}
