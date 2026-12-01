package com.socialapp.admin;

import com.socialapp.chat.ChatImageStorageService;
import com.socialapp.chat.ChatAudioStorageService;
import com.socialapp.chat.ChatMessage;
import com.socialapp.chat.ChatMessageReaction;
import com.socialapp.chat.ChatMessageReactionRepository;
import com.socialapp.chat.ChatMessageReadReceipt;
import com.socialapp.chat.ChatMessageReadReceiptRepository;
import com.socialapp.chat.ChatMessageRepository;
import com.socialapp.chat.Conversation;
import com.socialapp.chat.ConversationRepository;
import com.socialapp.chat.GroupCardRepository;
import com.socialapp.friends.FriendshipRepository;
import com.socialapp.events.EventService;
import com.socialapp.follow.UserFollowRepository;
import com.socialapp.notifications.PushSubscriptionRepository;
import com.socialapp.notifications.UserNotificationRepository;
import com.socialapp.post.PostCommentRepository;
import com.socialapp.post.PostCommentLikeRepository;
import com.socialapp.post.PostImageStorageService;
import com.socialapp.post.PostLikeRepository;
import com.socialapp.post.PostRepository;
import com.socialapp.post.PostService;
import com.socialapp.post.PostView;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminService {
    private final UserRepository users;
    private final PostRepository posts;
    private final FriendshipRepository friendships;
    private final UserFollowRepository follows;
    private final UserNotificationRepository notifications;
    private final PushSubscriptionRepository subscriptions;
    private final ConversationRepository conversations;
    private final GroupCardRepository groupCards;
    private final ChatMessageRepository messages;
    private final ChatMessageReactionRepository reactions;
    private final ChatMessageReadReceiptRepository readReceipts;
    private final PostLikeRepository postLikes;
    private final PostCommentRepository postComments;
    private final PostCommentLikeRepository postCommentLikes;
    private final PostService postService;
    private final EventService eventService;
    private final PostImageStorageService postImages;
    private final ChatImageStorageService chatImages;
    private final ChatAudioStorageService chatAudio;
    private final Path userPhotoDirectory;

    public AdminService(
            UserRepository users,
            PostRepository posts,
            FriendshipRepository friendships,
            UserFollowRepository follows,
            UserNotificationRepository notifications,
            PushSubscriptionRepository subscriptions,
            ConversationRepository conversations,
            GroupCardRepository groupCards,
            ChatMessageRepository messages,
            ChatMessageReactionRepository reactions,
            ChatMessageReadReceiptRepository readReceipts,
            PostLikeRepository postLikes,
            PostCommentRepository postComments,
            PostCommentLikeRepository postCommentLikes,
            PostService postService,
            EventService eventService,
            PostImageStorageService postImages,
            ChatImageStorageService chatImages,
            ChatAudioStorageService chatAudio,
            @Value("${app.upload-dir}") String uploadDirectory) {
        this.users = users;
        this.posts = posts;
        this.friendships = friendships;
        this.follows = follows;
        this.notifications = notifications;
        this.subscriptions = subscriptions;
        this.conversations = conversations;
        this.groupCards = groupCards;
        this.messages = messages;
        this.reactions = reactions;
        this.readReceipts = readReceipts;
        this.postLikes = postLikes;
        this.postComments = postComments;
        this.postCommentLikes = postCommentLikes;
        this.postService = postService;
        this.eventService = eventService;
        this.postImages = postImages;
        this.chatImages = chatImages;
        this.chatAudio = chatAudio;
        this.userPhotoDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
    }

    @Transactional
    public List<AdminUserView> users() {
        return users.findAllByOrderByUsernameAsc().stream()
                .map(AdminUserView::from)
                .toList();
    }

    @Transactional
    public List<PostView> posts() {
        return postService.postsForAdmin();
    }

    @Transactional
    public void deletePost(Long postId) throws IOException {
        var post = posts.findById(postId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wpisu"));
        postImages.delete(post.getImagePath());
        postLikes.deleteByPost_IdIn(List.of(postId));
        deleteCommentLikesForPosts(List.of(postId));
        postComments.deleteByPost_IdIn(List.of(postId));
        posts.delete(post);
    }

    @Transactional(rollbackOn = IOException.class)
    public void deleteUser(Long userId, UserAccount administrator) throws IOException {
        if (userId.equals(administrator.getId())) {
            throw new IllegalArgumentException("Nie możesz usunąć własnego konta z panelu administratora");
        }

        var target = users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
        if (target.isAdmin()) {
            throw new IllegalArgumentException("Nie można usunąć konta administratora");
        }

        eventService.deleteUserData(target);
        deletePosts(target);
        postLikes.deleteByUser(target);
        postCommentLikes.deleteByUser(target);
        deleteCommentsByAuthor(target);
        deleteConversations(target);
        groupCards.deleteByRecipientIdOrIssuerId(userId, userId);
        friendships.deleteByRequesterOrRecipient(target, target);
        follows.deleteByFollowerOrFollowed(target, target);
        notifications.deleteByRecipientOrActor(target, target);
        subscriptions.deleteByUser(target);
        deleteUserPhoto(target);
        users.delete(target);
    }

    private void deletePosts(UserAccount target) throws IOException {
        var userPosts = posts.findByAuthor_IdOrderByCreatedAtDesc(target.getId());
        var postIds = userPosts.stream().map(post -> post.getId()).toList();
        if (!postIds.isEmpty()) {
            postLikes.deleteByPost_IdIn(postIds);
            deleteCommentLikesForPosts(postIds);
            postComments.deleteByPost_IdIn(postIds);
        }
        for (var post : userPosts) {
            postImages.delete(post.getImagePath());
        }
        posts.deleteAll(userPosts);
    }

    private void deleteCommentLikesForPosts(List<Long> postIds) {
        var commentIds = postComments.findByPost_IdIn(postIds).stream()
                .map(comment -> comment.getId())
                .toList();
        if (!commentIds.isEmpty()) {
            postCommentLikes.deleteByComment_IdIn(commentIds);
        }
    }

    private void deleteCommentsByAuthor(UserAccount author) {
        var commentIds = postComments.findByAuthor(author).stream()
                .map(comment -> comment.getId())
                .toList();
        if (!commentIds.isEmpty()) {
            postCommentLikes.deleteByComment_IdIn(commentIds);
            postComments.deleteByAuthor(author);
        }
    }

    private void deleteConversations(UserAccount target) throws IOException {
        var messagesToDelete = new LinkedHashMap<Long, ChatMessage>();
        var conversationsToDelete = new ArrayList<Conversation>();

        for (var conversation : conversations.findForUser(target)) {
            if (!conversation.isGroup()) {
                addMessages(messagesToDelete, messages.findByConversation(conversation));
                conversationsToDelete.add(conversation);
                continue;
            }

            addMessages(messagesToDelete, messages.findByConversationAndSender(conversation, target));
            conversation.removeParticipant(target);
            var remainingParticipants = conversation.getParticipants();
            if (remainingParticipants.isEmpty()) {
                addMessages(messagesToDelete, messages.findByConversation(conversation));
                conversationsToDelete.add(conversation);
            } else {
                conversation.replaceUserReferences(target, remainingParticipants.get(0));
                conversations.save(conversation);
            }
        }

        var reactionsToDelete = new LinkedHashMap<Long, ChatMessageReaction>();
        var receiptsToDelete = new LinkedHashMap<Long, ChatMessageReadReceipt>();
        readReceipts.findByReader(target).forEach(
                receipt -> receiptsToDelete.put(receipt.getId(), receipt));
        reactions.findByUser(target).forEach(reaction -> reactionsToDelete.put(reaction.getId(), reaction));
        if (!messagesToDelete.isEmpty()) {
            messages.findByReplyTo_IdIn(messagesToDelete.keySet())
                    .forEach(message -> message.setReplyTo(null));
            reactions.findByMessage_IdIn(messagesToDelete.keySet()).forEach(
                    reaction -> reactionsToDelete.put(reaction.getId(), reaction));
            readReceipts.findByMessage_IdInOrderByReadAtAsc(messagesToDelete.keySet()).forEach(
                    receipt -> receiptsToDelete.put(receipt.getId(), receipt));
        }
        reactions.deleteAll(reactionsToDelete.values());
        readReceipts.deleteAll(receiptsToDelete.values());

        for (var message : messagesToDelete.values()) {
            chatImages.delete(message.getImagePath());
            chatAudio.delete(message.getAudioPath());
        }
        messages.deleteAll(messagesToDelete.values());
        messages.flush();

        var deletedConversationIds = conversationsToDelete.stream()
                .map(Conversation::getId)
                .toList();
        if (!deletedConversationIds.isEmpty()) {
            groupCards.deleteByConversationIdIn(deletedConversationIds);
            notifications.deleteByConversationIdIn(deletedConversationIds);
            conversations.deleteAll(conversationsToDelete);
        }
    }

    private void addMessages(Map<Long, ChatMessage> messagesToDelete, List<ChatMessage> toAdd) {
        toAdd.forEach(message -> messagesToDelete.put(message.getId(), message));
    }

    private void deleteUserPhoto(UserAccount user) throws IOException {
        var photoPath = user.getPhotoPath();
        if (photoPath == null) {
            return;
        }
        var photo = userPhotoDirectory.resolve(photoPath).normalize();
        if (!photo.getParent().equals(userPhotoDirectory)) {
            throw new IllegalArgumentException("Nieprawidłowa ścieżka zdjęcia profilowego");
        }
        Files.deleteIfExists(photo);
    }
}
