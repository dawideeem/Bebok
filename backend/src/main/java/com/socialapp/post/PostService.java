package com.socialapp.post;

import com.socialapp.friends.Friendship;
import com.socialapp.friends.FriendshipRepository;
import com.socialapp.notifications.UserNotificationService;
import com.socialapp.user.UserAccount;
import com.socialapp.user.UserRepository;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PostService {
    private static final int MAX_CONTENT_LENGTH = 2000;
    private static final int MAX_COMMENT_LENGTH = 1000;
    private static final int COMMENT_PAGE_SIZE = 20;
    private static final int FEED_PAGE_SIZE = 8;
    private static final int MAX_FEED_SEARCH_LENGTH = 100;

    private final PostRepository posts;
    private final PostLikeRepository likes;
    private final PostCommentRepository comments;
    private final PostCommentLikeRepository commentLikes;
    private final UserRepository users;
    private final FriendshipRepository friendships;
    private final PostImageStorageService images;
    private final UserNotificationService notifications;

    public PostService(
            PostRepository posts,
            PostLikeRepository likes,
            PostCommentRepository comments,
            PostCommentLikeRepository commentLikes,
            UserRepository users,
            FriendshipRepository friendships,
            PostImageStorageService images,
            UserNotificationService notifications) {
        this.posts = posts;
        this.likes = likes;
        this.comments = comments;
        this.commentLikes = commentLikes;
        this.users = users;
        this.friendships = friendships;
        this.images = images;
        this.notifications = notifications;
    }

    @Transactional
    public List<PostView> feed(UserAccount currentUser) {
        var authorIds = new LinkedHashSet<Long>();
        authorIds.add(currentUser.getId());
        friendships.findAcceptedFor(currentUser).stream()
                .map(friendship -> otherUser(friendship, currentUser))
                .map(UserAccount::getId)
                .forEach(authorIds::add);
        return postViews(posts.findTop50ByAuthor_IdInOrderByCreatedAtDesc(authorIds), currentUser);
    }

    @Transactional
    public PostFeedPage feedPage(
            UserAccount currentUser, String search, Instant beforeCreatedAt, Long beforeId) {
        if ((beforeCreatedAt == null) != (beforeId == null)) {
            throw new IllegalArgumentException("Kursor wpisów jest nieprawidłowy");
        }
        var normalizedSearch = search == null ? "" : search.trim();
        if (normalizedSearch.length() > MAX_FEED_SEARCH_LENGTH) {
            throw new IllegalArgumentException("Fraza wyszukiwania może mieć maksymalnie 100 znaków");
        }

        var authorIds = new LinkedHashSet<Long>();
        authorIds.add(currentUser.getId());
        friendships.findAcceptedFor(currentUser).stream()
                .map(friendship -> otherUser(friendship, currentUser))
                .map(UserAccount::getId)
                .forEach(authorIds::add);
        var page = posts.findFeedPage(
                authorIds,
                normalizedSearch,
                beforeCreatedAt != null,
                beforeCreatedAt,
                beforeId,
                PageRequest.of(0, FEED_PAGE_SIZE + 1));
        var hasMore = page.size() > FEED_PAGE_SIZE;
        var visiblePage = hasMore ? page.subList(0, FEED_PAGE_SIZE) : page;
        return new PostFeedPage(postViews(visiblePage, currentUser), hasMore);
    }

    @Transactional
    public List<PostView> postsForUser(Long authorId, UserAccount currentUser) {
        var author = users.findById(authorId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika"));
        ensureCanView(author, currentUser);
        return postViews(posts.findByAuthor_IdOrderByCreatedAtDesc(authorId), currentUser);
    }

    @Transactional
    public List<PostView> postsForAdmin() {
        return postViews(posts.findAllByOrderByCreatedAtDesc(), null);
    }

    @Transactional
    public PostView getPost(Long postId, UserAccount currentUser) {
        return postViews(List.of(requireVisiblePost(postId, currentUser)), currentUser).getFirst();
    }

    @Transactional
    public PostView like(Long postId, UserAccount currentUser) {
        var post = requireVisiblePost(postId, currentUser);
        likes.findByPostAndUser(post, currentUser)
                .orElseGet(() -> {
                    var like = likes.save(new PostLike(post, currentUser));
                    notifications.notifyPostLiked(currentUser, post.getAuthor(), post.getId());
                    return like;
                });
        return postViews(List.of(post), currentUser).getFirst();
    }

    @Transactional
    public PostView unlike(Long postId, UserAccount currentUser) {
        var post = requireVisiblePost(postId, currentUser);
        likes.findByPostAndUser(post, currentUser).ifPresent(likes::delete);
        return postViews(List.of(post), currentUser).getFirst();
    }

    @Transactional
    public List<PostLikerView> likers(Long postId, UserAccount currentUser) {
        var post = requireVisiblePost(postId, currentUser);
        return likes.findByPost_IdOrderByCreatedAtAsc(post.getId()).stream()
                .map(like -> PostLikerView.from(like.getUser()))
                .toList();
    }

    @Transactional
    public PostCommentPage comments(Long postId, Long beforeCommentId, UserAccount currentUser) {
        requireVisiblePost(postId, currentUser);
        var pageable = PageRequest.of(0, COMMENT_PAGE_SIZE + 1);
        var page = beforeCommentId == null
                ? comments.findByPost_IdOrderByIdDesc(postId, pageable)
                : comments.findByPost_IdAndIdLessThanOrderByIdDesc(postId, beforeCommentId, pageable);
        var hasMore = page.size() > COMMENT_PAGE_SIZE;
        var visiblePage = hasMore ? page.subList(0, COMMENT_PAGE_SIZE) : page;
        return new PostCommentPage(
                commentViews(visiblePage.reversed(), currentUser),
                hasMore);
    }

    @Transactional
    public PostCommentView likeComment(Long postId, Long commentId, UserAccount currentUser) {
        requireVisiblePost(postId, currentUser);
        var comment = requireComment(postId, commentId);
        commentLikes.findByCommentAndUser(comment, currentUser)
                .orElseGet(() -> {
                    var like = commentLikes.save(new PostCommentLike(comment, currentUser));
                    notifications.notifyCommentLiked(currentUser, comment.getAuthor(), postId);
                    return like;
                });
        return commentViews(List.of(comment), currentUser).getFirst();
    }

    @Transactional
    public PostCommentView unlikeComment(Long postId, Long commentId, UserAccount currentUser) {
        requireVisiblePost(postId, currentUser);
        var comment = requireComment(postId, commentId);
        commentLikes.findByCommentAndUser(comment, currentUser).ifPresent(commentLikes::delete);
        return commentViews(List.of(comment), currentUser).getFirst();
    }

    @Transactional
    public PostCommentView addComment(
            Long postId, UserAccount author, AddPostCommentRequest request) {
        var post = requireVisiblePost(postId, author);
        var content = request.content().trim();
        if (content.isEmpty() || content.length() > MAX_COMMENT_LENGTH) {
            throw new IllegalArgumentException("Komentarz musi mieć od 1 do 1000 znaków");
        }
        var savedComment = comments.save(new PostComment(post, author, content));
        notifications.notifyNewComment(author, post.getId());
        return PostCommentView.from(savedComment, 0, false);
    }

    @Transactional
    public PostView create(UserAccount author, String content, MultipartFile image) throws IOException {
        var normalizedContent = normalizeContent(content);
        var imagePath = image == null || image.isEmpty() ? null : images.store(image);
        ensureHasContent(normalizedContent, imagePath);
        var savedPost = posts.save(new Post(author, normalizedContent, imagePath));
        notifications.notifyNewPost(author);
        return postViews(List.of(savedPost), author).getFirst();
    }

    @Transactional
    public PostView update(
            Long postId,
            UserAccount currentUser,
            String content,
            MultipartFile image,
            boolean removeImage) throws IOException {
        var post = requireOwnedPost(postId, currentUser);
        if (removeImage && image != null && !image.isEmpty()) {
            throw new IllegalArgumentException("Nie można jednocześnie usunąć i dodać zdjęcia");
        }

        var normalizedContent = content == null ? post.getContent() : normalizeContent(content);
        var oldImagePath = post.getImagePath();
        var newImagePath = oldImagePath;
        if (removeImage) {
            newImagePath = null;
        } else if (image != null && !image.isEmpty()) {
            newImagePath = images.store(image);
        }
        ensureHasContent(normalizedContent, newImagePath);

        post.setContent(normalizedContent);
        post.setImagePath(newImagePath);
        var updatedPost = posts.save(post);
        if (oldImagePath != null && !oldImagePath.equals(newImagePath)) {
            images.delete(oldImagePath);
        }
        return postViews(List.of(updatedPost), currentUser).getFirst();
    }

    @Transactional
    public void delete(Long postId, UserAccount currentUser) throws IOException {
        var post = requireOwnedPost(postId, currentUser);
        images.delete(post.getImagePath());
        likes.deleteByPost_IdIn(List.of(postId));
        deleteCommentLikesForPosts(List.of(postId));
        comments.deleteByPost_IdIn(List.of(postId));
        posts.delete(post);
    }

    @Transactional
    public Post requireVisiblePost(Long postId, UserAccount currentUser) {
        var post = posts.findById(postId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wpisu"));
        ensureCanView(post.getAuthor(), currentUser);
        return post;
    }

    private List<PostView> postViews(List<Post> selectedPosts, UserAccount currentUser) {
        if (selectedPosts.isEmpty()) {
            return List.of();
        }
        var postIds = selectedPosts.stream().map(Post::getId).toList();
        var likeCounts = new HashMap<Long, Long>();
        likes.countByPostIds(postIds).forEach(
                count -> likeCounts.put(count.getPostId(), count.getLikeCount()));
        var commentCounts = new HashMap<Long, Long>();
        comments.countByPostIds(postIds).forEach(
                count -> commentCounts.put(count.getPostId(), count.getCommentCount()));
        Set<Long> likedPostIds = currentUser == null
                ? Set.of()
                : likes.findByPost_IdInAndUser(postIds, currentUser).stream()
                        .map(like -> like.getPost().getId())
                        .collect(Collectors.toSet());
        return selectedPosts.stream()
                .map(post -> PostView.from(
                        post,
                        likeCounts.getOrDefault(post.getId(), 0L),
                        commentCounts.getOrDefault(post.getId(), 0L),
                        likedPostIds.contains(post.getId())))
                .toList();
    }

    private List<PostCommentView> commentViews(
            List<PostComment> selectedComments, UserAccount currentUser) {
        if (selectedComments.isEmpty()) {
            return List.of();
        }
        var commentIds = selectedComments.stream().map(PostComment::getId).toList();
        var likeCounts = new HashMap<Long, Long>();
        commentLikes.countByCommentIds(commentIds).forEach(
                count -> likeCounts.put(count.getCommentId(), count.getLikeCount()));
        var likedCommentIds = commentLikes.findByComment_IdInAndUser(commentIds, currentUser).stream()
                .map(like -> like.getComment().getId())
                .collect(Collectors.toSet());
        return selectedComments.stream()
                .map(comment -> PostCommentView.from(
                        comment,
                        likeCounts.getOrDefault(comment.getId(), 0L),
                        likedCommentIds.contains(comment.getId())))
                .toList();
    }

    private PostComment requireComment(Long postId, Long commentId) {
        return comments.findByIdAndPost_Id(commentId, postId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono komentarza"));
    }

    private void deleteCommentLikesForPosts(List<Long> postIds) {
        var commentIds = comments.findByPost_IdIn(postIds).stream()
                .map(PostComment::getId)
                .toList();
        if (!commentIds.isEmpty()) {
            commentLikes.deleteByComment_IdIn(commentIds);
        }
    }

    private Post requireOwnedPost(Long postId, UserAccount currentUser) {
        var post = posts.findById(postId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wpisu"));
        if (!post.getAuthor().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Możesz edytować i usuwać tylko własne wpisy");
        }
        return post;
    }

    private void ensureCanView(UserAccount author, UserAccount currentUser) {
        if (currentUser.isAdmin() || author.getId().equals(currentUser.getId())) {
            return;
        }
        var isFriend = friendships.findBetween(author, currentUser).stream()
                .anyMatch(friendship -> friendship.getStatus() == Friendship.Status.ACCEPTED);
        if (!isFriend) {
            throw new IllegalArgumentException("Wpisy są dostępne tylko dla znajomych");
        }
    }

    private UserAccount otherUser(Friendship friendship, UserAccount user) {
        return friendship.getRequester().getId().equals(user.getId())
                ? friendship.getRecipient()
                : friendship.getRequester();
    }

    private String normalizeContent(String content) {
        var normalized = content == null ? "" : content.trim();
        if (normalized.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("Wpis może mieć maksymalnie 2000 znaków");
        }
        return normalized;
    }

    private void ensureHasContent(String content, String imagePath) {
        if (content.isBlank() && imagePath == null) {
            throw new IllegalArgumentException("Wpis musi zawierać tekst lub zdjęcie");
        }
    }
}
