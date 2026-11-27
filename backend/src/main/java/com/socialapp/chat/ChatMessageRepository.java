package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findByConversationOrderByIdDesc(Conversation conversation, Pageable pageable);

    Optional<ChatMessage> findByIdAndConversation(Long id, Conversation conversation);

    List<ChatMessage> findByConversationAndIdLessThanOrderByIdDesc(
            Conversation conversation, Long beforeMessageId, Pageable pageable);

    List<ChatMessage> findByConversation(Conversation conversation);

    List<ChatMessage> findByConversationAndSender(Conversation conversation, UserAccount sender);

    List<ChatMessage> findBySender(UserAccount sender);

    List<ChatMessage> findByConversationAndSenderNotAndDisplayedAtIsNullOrderBySentAtAsc(
            Conversation conversation, UserAccount sender);

    List<ChatMessage> findByConversationAndSenderNotOrderBySentAtAsc(
            Conversation conversation, UserAccount sender);

    List<ChatMessage> findTop1ByConversationOrderByIdDesc(Conversation conversation);
}
