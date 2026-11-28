package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupNicknameRepository extends JpaRepository<GroupNickname, Long> {
    List<GroupNickname> findByConversation(Conversation conversation);
    Optional<GroupNickname> findByConversationAndUser(Conversation conversation, UserAccount user);
}
