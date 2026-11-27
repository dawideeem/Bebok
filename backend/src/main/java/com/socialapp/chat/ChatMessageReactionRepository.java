package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatMessageReactionRepository extends JpaRepository<ChatMessageReaction, Long> {
    List<ChatMessageReaction> findByMessage_IdIn(Collection<Long> messageIds);

    List<ChatMessageReaction> findByMessage_IdOrderByIdAsc(Long messageId);

    List<ChatMessageReaction> findByUser(UserAccount user);

    Optional<ChatMessageReaction> findByMessageAndUser(ChatMessage message, UserAccount user);
}
