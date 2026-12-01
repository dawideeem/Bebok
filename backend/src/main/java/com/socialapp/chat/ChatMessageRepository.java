package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findByConversationOrderByIdDesc(Conversation conversation, Pageable pageable);

    Optional<ChatMessage> findByIdAndConversation(Long id, Conversation conversation);

    @Query("""
            select message from ChatMessage message
            where message.conversation = :conversation
              and message.scratchCovered = false
              and message.id < :beforeId
              and (:photosOnly = false or message.imagePath is not null)
              and (:search = '' or locate(lower(:search), lower(message.content)) > 0)
            order by message.id desc
            """)
    List<ChatMessage> searchConversation(@Param("conversation") Conversation conversation,
                                         @Param("search") String search,
                                         @Param("photosOnly") boolean photosOnly,
                                         @Param("beforeId") Long beforeId, Pageable pageable);

    List<ChatMessage> findByReplyTo_IdIn(Collection<Long> messageIds);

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
