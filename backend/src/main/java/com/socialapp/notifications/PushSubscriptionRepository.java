package com.socialapp.notifications;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {
    Optional<PushSubscription> findByEndpoint(String endpoint);
    List<PushSubscription> findAllByUser_Id(Long userId);
    void deleteByUserAndEndpoint(UserAccount user, String endpoint);
    long deleteByUser(UserAccount user);
}
