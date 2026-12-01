package com.socialapp.events;

import com.socialapp.user.UserAccount;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EventPostRepository extends JpaRepository<EventPost, Long> {
    List<EventPost> findByEventAndIdLessThanOrderByIdDesc(CommunityEvent event, Long beforeId, Pageable pageable);
    List<EventPost> findByEvent(CommunityEvent event);
    List<EventPost> findByAuthor(UserAccount author);
}
