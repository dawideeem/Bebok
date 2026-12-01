package com.socialapp.events;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface CommunityEventRepository extends JpaRepository<CommunityEvent, Long> {
    @Query("""
            select distinct e from CommunityEvent e
            left join EventInvitation i on i.event = e
            where e.organizer = :user or i.user = :user
            order by e.startsAt desc, e.id desc
            """)
    List<CommunityEvent> findVisibleTo(@Param("user") UserAccount user);
    List<CommunityEvent> findByOrganizer(UserAccount organizer);
}
