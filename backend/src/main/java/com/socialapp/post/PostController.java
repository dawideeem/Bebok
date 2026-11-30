package com.socialapp.post;

import com.socialapp.user.UserAccount;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/posts")
public class PostController {
    private final PostService posts;
    private final PostImageStorageService images;

    public PostController(PostService posts, PostImageStorageService images) {
        this.posts = posts;
        this.images = images;
    }

    @GetMapping
    public List<PostView> feed(@AuthenticationPrincipal UserAccount currentUser) {
        return posts.feed(currentUser);
    }

    @GetMapping("/feed")
    public PostFeedPage feedPage(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Instant beforeCreatedAt,
            @RequestParam(required = false) Long beforeId) {
        return posts.feedPage(currentUser, search, beforeCreatedAt, beforeId);
    }

    @GetMapping("/users/{userId}")
    public List<PostView> postsForUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.postsForUser(userId, currentUser);
    }

    @GetMapping("/{postId}")
    public PostView getPost(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.getPost(postId, currentUser);
    }

    @PutMapping("/{postId}/like")
    public PostView like(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.like(postId, currentUser);
    }

    @DeleteMapping("/{postId}/like")
    public PostView unlike(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.unlike(postId, currentUser);
    }

    @GetMapping("/{postId}/likes")
    public List<PostLikerView> likers(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.likers(postId, currentUser);
    }

    @GetMapping("/{postId}/comments")
    public PostCommentPage comments(
            @PathVariable Long postId,
            @RequestParam(required = false) Long beforeCommentId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.comments(postId, beforeCommentId, currentUser);
    }

    @PutMapping("/{postId}/comments/{commentId}/like")
    public PostCommentView likeComment(
            @PathVariable Long postId,
            @PathVariable Long commentId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.likeComment(postId, commentId, currentUser);
    }

    @DeleteMapping("/{postId}/comments/{commentId}/like")
    public PostCommentView unlikeComment(
            @PathVariable Long postId,
            @PathVariable Long commentId,
            @AuthenticationPrincipal UserAccount currentUser) {
        return posts.unlikeComment(postId, commentId, currentUser);
    }

    @PostMapping(path = "/{postId}/comments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PostCommentView addComment(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser,
            @Valid @RequestBody AddPostCommentRequest request) {
        return posts.addComment(postId, currentUser, request);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PostView create(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) String content,
            @RequestParam(required = false) MultipartFile image) throws IOException {
        return posts.create(currentUser, content, image);
    }

    @PutMapping(path = "/{postId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PostView update(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) String content,
            @RequestParam(required = false) MultipartFile image,
            @RequestParam(defaultValue = "false") boolean removeImage) throws IOException {
        return posts.update(postId, currentUser, content, image, removeImage);
    }

    @DeleteMapping("/{postId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser) throws IOException {
        posts.delete(postId, currentUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{postId}/image")
    @Transactional
    public ResponseEntity<FileSystemResource> image(
            @PathVariable Long postId,
            @AuthenticationPrincipal UserAccount currentUser) throws IOException {
        var post = posts.requireVisiblePost(postId, currentUser);
        var path = images.resolve(post.getImagePath());
        var mediaType = path.getFileName().toString().toLowerCase().endsWith(".png")
                ? MediaType.IMAGE_PNG
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noCache())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(new FileSystemResource(path));
    }
}
