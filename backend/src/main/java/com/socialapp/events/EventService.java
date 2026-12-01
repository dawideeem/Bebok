package com.socialapp.events;

import com.socialapp.friends.FriendshipRepository;
import com.socialapp.notifications.UserNotificationService;
import com.socialapp.post.PostImageStorageService;
import com.socialapp.user.UserAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

@Service
public class EventService {
    private static final Logger logger = LoggerFactory.getLogger(EventService.class);
    private static final int POST_PAGE_SIZE = 10;
    private final CommunityEventRepository events;
    private final EventInvitationRepository invitations;
    private final EventPostRepository posts;
    private final FriendshipRepository friendships;
    private final PostImageStorageService images;
    private final UserNotificationService notifications;

    public EventService(CommunityEventRepository events, EventInvitationRepository invitations,
                        EventPostRepository posts, FriendshipRepository friendships,
                        PostImageStorageService images, UserNotificationService notifications) {
        this.events = events;
        this.invitations = invitations;
        this.posts = posts;
        this.friendships = friendships;
        this.images = images;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<EventView> list(UserAccount user) {
        return events.findVisibleTo(user).stream().map(event -> view(event, user)).toList();
    }

    @Transactional(readOnly = true)
    public EventView get(Long id, UserAccount user) {
        return view(requireVisible(id, user), user);
    }

    @Transactional
    public EventView create(UserAccount organizer, String title, String description, String location,
                            Instant startsAt, List<Long> inviteeIds) {
        title = requiredText(title, 120, "Nazwa wydarzenia");
        location = requiredText(location, 255, "Miejsce");
        description = optionalText(description, 2000, "Opis");
        if (startsAt == null) {
            throw new IllegalArgumentException("Podaj datę i godzinę wydarzenia");
        }
        var invitees = validateInvitees(organizer, inviteeIds);
        var event = events.save(new CommunityEvent(organizer, title, description, location, startsAt));
        invite(event, organizer, invitees);
        return view(event, organizer);
    }

    @Transactional
    public EventView invite(Long id, UserAccount organizer, List<Long> inviteeIds) {
        var event = requireOrganizer(id, organizer);
        var invitees = validateInvitees(organizer, inviteeIds);
        if (invitees.isEmpty()) {
            throw new IllegalArgumentException("Wybierz osoby do zaproszenia");
        }
        var existingIds = new HashSet<Long>();
        invitations.findByEventOrderByIdAsc(event).forEach(invitation -> existingIds.add(invitation.getUser().getId()));
        for (var invitee : invitees) {
            if (existingIds.contains(invitee.getId())) {
                throw new IllegalArgumentException("Ta osoba została już zaproszona");
            }
        }
        invite(event, organizer, invitees);
        return view(event, organizer);
    }

    @Transactional
    public EventView respond(Long id, UserAccount user, EventInvitation.Status status) {
        if (status != EventInvitation.Status.ACCEPTED && status != EventInvitation.Status.DECLINED) {
            throw new IllegalArgumentException("Wybierz odpowiedź na zaproszenie");
        }
        var event = requireVisible(id, user);
        var invitation = invitations.findByEventAndUser(event, user)
                .orElseThrow(() -> new AccessDeniedException("Nie masz zaproszenia na to wydarzenie"));
        invitation.setStatus(status);
        return view(event, user);
    }

    @Transactional
    public EventView updateCover(Long id, UserAccount organizer, MultipartFile image) throws IOException {
        var event = requireOrganizer(id, organizer);
        var path = storeImage(image);
        deleteImageAfterCommit(event.getCoverPath());
        event.setCoverPath(path);
        return view(event, organizer);
    }

    @Transactional(readOnly = true)
    public Path cover(Long id, UserAccount user) {
        return images.resolve(requireVisible(id, user).getCoverPath());
    }

    @Transactional(readOnly = true)
    public EventPostPage posts(Long id, UserAccount user, Long beforeId) {
        var event = requireParticipant(id, user);
        if (beforeId != null && beforeId <= 0) {
            throw new IllegalArgumentException("Nieprawidłowy kursor wpisów");
        }
        var page = posts.findByEventAndIdLessThanOrderByIdDesc(
                event, beforeId == null ? Long.MAX_VALUE : beforeId, PageRequest.of(0, POST_PAGE_SIZE + 1));
        var hasMore = page.size() > POST_PAGE_SIZE;
        var visible = hasMore ? page.subList(0, POST_PAGE_SIZE) : page;
        return new EventPostPage(visible.stream().map(EventPostPage.Post::from).toList(), hasMore);
    }

    @Transactional
    public EventPostPage.Post addPost(Long id, UserAccount user, String content, MultipartFile image)
            throws IOException {
        var event = requireParticipant(id, user);
        var normalized = optionalText(content, 2000, "Treść wpisu");
        if (normalized.isEmpty() && (image == null || image.isEmpty())) {
            throw new IllegalArgumentException("Dodaj treść lub zdjęcie");
        }
        var path = image == null || image.isEmpty() ? null : storeImage(image);
        return EventPostPage.Post.from(posts.save(new EventPost(event, user, normalized, path)));
    }

    @Transactional(readOnly = true)
    public Path postImage(Long id, Long postId, UserAccount user) {
        requireParticipant(id, user);
        var post = posts.findById(postId)
                .filter(item -> item.getEvent().getId().equals(id))
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wpisu"));
        return images.resolve(post.getImagePath());
    }

    @Transactional
    public void deletePost(Long id, Long postId, UserAccount user) {
        var event = requireParticipant(id, user);
        var post = posts.findById(postId)
                .filter(item -> item.getEvent().getId().equals(id))
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wpisu"));
        if (!post.getAuthor().getId().equals(user.getId())
                && !event.getOrganizer().getId().equals(user.getId())) {
            throw new AccessDeniedException("Nie możesz usunąć tego wpisu");
        }
        deleteImageAfterCommit(post.getImagePath());
        posts.delete(post);
    }

    @Transactional
    public void delete(Long id, UserAccount user) {
        deleteEvent(requireOrganizer(id, user));
    }

    @Transactional
    public void deleteUserData(UserAccount user) {
        for (var event : events.findByOrganizer(user)) {
            deleteEvent(event);
        }
        posts.flush();
        for (var post : posts.findByAuthor(user)) {
            deleteImageAfterCommit(post.getImagePath());
            posts.delete(post);
        }
        invitations.deleteByUser(user);
        posts.flush();
    }

    private void deleteEvent(CommunityEvent event) {
        for (var post : posts.findByEvent(event)) {
            deleteImageAfterCommit(post.getImagePath());
            posts.delete(post);
        }
        posts.flush();
        invitations.deleteByEvent(event);
        invitations.flush();
        notifications.removeEventNotifications(event.getId());
        deleteImageAfterCommit(event.getCoverPath());
        events.delete(event);
        events.flush();
    }

    private void invite(CommunityEvent event, UserAccount organizer, List<UserAccount> invitees) {
        invitations.saveAll(invitees.stream().map(invitee -> new EventInvitation(event, invitee)).toList());
        notifications.notifyEventInvitations(organizer, invitees, event.getId());
    }

    private List<UserAccount> validateInvitees(UserAccount organizer, List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        if (ids.stream().anyMatch(id -> id == null) || new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException("Wybierz różnych znajomych");
        }
        if (ids.isEmpty()) return List.of();
        var friendsById = new HashMap<Long, UserAccount>();
        friendships.findAcceptedFor(organizer).forEach(friendship -> {
            var friend = friendship.getRequester().getId().equals(organizer.getId())
                    ? friendship.getRecipient() : friendship.getRequester();
            friendsById.put(friend.getId(), friend);
        });
        var result = new ArrayList<UserAccount>();
        for (var id : ids) {
            var user = friendsById.get(id);
            if (user == null || id.equals(organizer.getId())) {
                throw new IllegalArgumentException("Możesz zapraszać tylko swoich znajomych");
            }
            result.add(user);
        }
        return result;
    }

    private CommunityEvent requireVisible(Long id, UserAccount user) {
        var event = events.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wydarzenia"));
        if (!event.getOrganizer().getId().equals(user.getId())
                && invitations.findByEventAndUser(event, user).isEmpty()) {
            throw new AccessDeniedException("Nie masz dostępu do tego wydarzenia");
        }
        return event;
    }

    private CommunityEvent requireParticipant(Long id, UserAccount user) {
        var event = requireVisible(id, user);
        if (!event.getOrganizer().getId().equals(user.getId())
                && invitations.findByEventAndUser(event, user)
                .filter(invitation -> invitation.getStatus() == EventInvitation.Status.ACCEPTED).isEmpty()) {
            throw new AccessDeniedException("Potwierdź udział, aby zobaczyć i dodawać wpisy");
        }
        return event;
    }

    private CommunityEvent requireOrganizer(Long id, UserAccount user) {
        var event = requireVisible(id, user);
        if (!event.getOrganizer().getId().equals(user.getId())) {
            throw new AccessDeniedException("Tylko organizator może to zrobić");
        }
        return event;
    }

    private EventView view(CommunityEvent event, UserAccount user) {
        var eventInvitations = invitations.findByEventOrderByIdAsc(event);
        var status = event.getOrganizer().getId().equals(user.getId()) ? "ORGANIZER"
                : eventInvitations.stream().filter(invitation -> invitation.getUser().getId().equals(user.getId()))
                        .findFirst().orElseThrow().getStatus().name();
        return EventView.from(event, eventInvitations, status);
    }

    private String storeImage(MultipartFile image) throws IOException {
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException("Wybierz zdjęcie");
        }
        var path = images.store(image);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteImage(path);
                }
            }
        });
        return path;
    }

    private void deleteImageAfterCommit(String path) {
        if (path == null) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteImage(path);
            }
        });
    }

    private void deleteImage(String path) {
        try {
            images.delete(path);
        } catch (IOException exception) {
            logger.error("Nie udało się usunąć zdjęcia wydarzenia {}", path, exception);
        }
    }

    private String requiredText(String value, int maxLength, String label) {
        var normalized = optionalText(value, maxLength, label);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(label + " jest wymagane");
        }
        return normalized;
    }

    private String optionalText(String value, int maxLength, String label) {
        var normalized = value == null ? "" : value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(label + " może mieć maksymalnie " + maxLength + " znaków");
        }
        return normalized;
    }
}
