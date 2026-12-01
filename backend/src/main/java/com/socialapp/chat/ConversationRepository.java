package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Conversation c where c.id = :id")
    Optional<Conversation> findLockedById(@Param("id") Long id);
    @Query("""
            select c from Conversation c
            where c.group = false and c.firstUser = :first and c.secondUser = :second
            """)
    Optional<Conversation> findByFirstUserAndSecondUser(
            @Param("first") UserAccount firstUser, @Param("second") UserAccount secondUser);

    @Query("""
            select c from Conversation c
            where c.firstUser = :user or c.secondUser = :user or :user member of c.participants
            """)
    List<Conversation> findForUser(@Param("user") UserAccount user);
}
