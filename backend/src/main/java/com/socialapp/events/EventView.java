package com.socialapp.events;

import com.socialapp.user.PublicProfile;
import java.time.Instant;
import java.util.List;

public record EventView(Long id, String title, String description, String location, Instant startsAt,
                        String coverUrl, PublicProfile organizer, String ownStatus, List<Participant> participants) {
    public record Participant(PublicProfile user, EventInvitation.Status status) {}
    public static EventView from(CommunityEvent event, List<EventInvitation> invitations, String ownStatus) {
        return new EventView(event.getId(), event.getTitle(), event.getDescription(), event.getLocation(),
                event.getStartsAt(), event.getCoverPath() == null ? null : "/api/events/" + event.getId() + "/cover",
                PublicProfile.from(event.getOrganizer()), ownStatus,
                invitations.stream().map(invitation ->
                        new Participant(PublicProfile.from(invitation.getUser()), invitation.getStatus())).toList());
    }
}
