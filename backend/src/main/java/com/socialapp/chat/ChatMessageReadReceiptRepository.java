package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ChatMessageReadReceiptRepository extends JpaRepository<ChatMessageReadReceipt, Long> {
    List<ChatMessageReadReceipt> findByMessage_IdInOrderByReadAtAsc(Collection<Long> messageIds);

    List<ChatMessageReadReceipt> findByReaderAndMessage_IdIn(
            UserAccount reader, Collection<Long> messageIds);

    List<ChatMessageReadReceipt> findByReader(UserAccount reader);
}
