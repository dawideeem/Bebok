package com.socialapp.friends;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {
    @Query("""
            select f from Friendship f
            where (f.requester = :first and f.recipient = :second)
               or (f.requester = :second and f.recipient = :first)
            order by f.id desc
            """)
    List<Friendship> findBetween(@Param("first") UserAccount first, @Param("second") UserAccount second);

    @EntityGraph(attributePaths = {"requester", "recipient"})
    @Query("""
            select f from Friendship f
            where f.status = com.socialapp.friends.Friendship.Status.ACCEPTED
              and (f.requester = :user or f.recipient = :user)
            order by f.createdAt desc
            """)
    List<Friendship> findAcceptedFor(@Param("user") UserAccount user);

    @Query("""
            select f from Friendship f
            where f.status = com.socialapp.friends.Friendship.Status.PENDING
              and (f.requester = :user or f.recipient = :user)
            order by f.createdAt desc
            """)
    List<Friendship> findPendingFor(@Param("user") UserAccount user);

    @Query("""
            select f from Friendship f
            where f.id = :id and f.recipient = :recipient
              and f.status = com.socialapp.friends.Friendship.Status.PENDING
            """)
    Optional<Friendship> findIncomingPending(@Param("id") Long id, @Param("recipient") UserAccount recipient);

    long deleteByRequesterOrRecipient(UserAccount requester, UserAccount recipient);
}
