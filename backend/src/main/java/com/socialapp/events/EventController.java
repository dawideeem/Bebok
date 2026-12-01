package com.socialapp.events;

import com.socialapp.user.UserAccount;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/events")
public class EventController {
    private final EventService events;

    public EventController(EventService events) { this.events = events; }

    public record CreateRequest(String title, String description, String location, Instant startsAt,
                                List<Long> inviteeIds) {}
    public record InviteRequest(List<Long> inviteeIds) {}
    public record ResponseRequest(EventInvitation.Status status) {}

    @GetMapping
    public List<EventView> list(@AuthenticationPrincipal UserAccount user) { return events.list(user); }

    @GetMapping("/{id}")
    public EventView get(@PathVariable Long id, @AuthenticationPrincipal UserAccount user) {
        return events.get(id, user);
    }

    @PostMapping
    public EventView create(@AuthenticationPrincipal UserAccount user, @RequestBody CreateRequest request) {
        return events.create(user, request.title(), request.description(), request.location(),
                request.startsAt(), request.inviteeIds());
    }

    @PostMapping("/{id}/invitations")
    public EventView invite(@PathVariable Long id, @AuthenticationPrincipal UserAccount user,
                            @RequestBody InviteRequest request) {
        return events.invite(id, user, request.inviteeIds());
    }

    @PutMapping("/{id}/response")
    public EventView respond(@PathVariable Long id, @AuthenticationPrincipal UserAccount user,
                             @RequestBody ResponseRequest request) {
        return events.respond(id, user, request.status());
    }

    @PutMapping(path = "/{id}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventView cover(@PathVariable Long id, @AuthenticationPrincipal UserAccount user,
                           @RequestParam MultipartFile image) throws IOException {
        return events.updateCover(id, user, image);
    }

    @GetMapping("/{id}/cover")
    public ResponseEntity<FileSystemResource> cover(@PathVariable Long id, @AuthenticationPrincipal UserAccount user) {
        return image(events.cover(id, user));
    }

    @GetMapping("/{id}/posts")
    public EventPostPage posts(@PathVariable Long id, @AuthenticationPrincipal UserAccount user,
                               @RequestParam(required = false) Long beforeId) {
        return events.posts(id, user, beforeId);
    }

    @PostMapping(path = "/{id}/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventPostPage.Post post(@PathVariable Long id, @AuthenticationPrincipal UserAccount user,
                                   @RequestParam(required = false) String content,
                                   @RequestParam(required = false) MultipartFile image) throws IOException {
        return events.addPost(id, user, content, image);
    }

    @GetMapping("/{id}/posts/{postId}/image")
    public ResponseEntity<FileSystemResource> postImage(@PathVariable Long id, @PathVariable Long postId,
                                                       @AuthenticationPrincipal UserAccount user) {
        return image(events.postImage(id, postId, user));
    }

    @DeleteMapping("/{id}/posts/{postId}")
    public ResponseEntity<Void> deletePost(@PathVariable Long id, @PathVariable Long postId,
                                           @AuthenticationPrincipal UserAccount user) {
        events.deletePost(id, postId, user);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserAccount user) {
        events.delete(id, user);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<FileSystemResource> image(Path path) {
        var type = path.getFileName().toString().toLowerCase().endsWith(".png")
                ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noCache())
                .body(new FileSystemResource(path));
    }
}
