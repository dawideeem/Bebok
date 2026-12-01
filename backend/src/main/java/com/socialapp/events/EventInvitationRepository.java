package com.socialapp.events;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EventInvitationRepository extends JpaRepository<EventInvitation, Long> {
    Optional<EventInvitation> findByEventAndUser(CommunityEvent event, UserAccount user);
    List<EventInvitation> findByEventOrderByIdAsc(CommunityEvent event);
    void deleteByEvent(CommunityEvent event);
    void deleteByUser(UserAccount user);
}
