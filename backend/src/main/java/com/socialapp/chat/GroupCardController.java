package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/chats/{conversationId}/cards")
public class GroupCardController {
    private final GroupCardService cards;
    public GroupCardController(GroupCardService cards) {
        this.cards = cards;
    }

    @GetMapping
    public List<GroupCardStatus> list(@PathVariable Long conversationId,
                                      @AuthenticationPrincipal UserAccount user) {
        return cards.statuses(conversationId, user);
    }
}
