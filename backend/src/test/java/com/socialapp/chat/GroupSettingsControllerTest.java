package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

class GroupSettingsControllerTest {
    @Test
    void broadcastDoesNotShareTheVotersOwnVote() throws Exception {
        var settings = mock(GroupSettingsService.class);
        var chats = mock(ChatService.class);
        var messaging = mock(SimpMessagingTemplate.class);
        var controller = new GroupSettingsController(settings, chats, messaging, mock(GroupCardService.class));
        var user = mock(UserAccount.class);
        var proposal = mock(GroupChangeProposal.class);
        var view = new GroupChangeProposalView(10L, "YELLOW_CARD", "PENDING", "Żółta kartka",
                null, null, null, Instant.now(), 1, 0, true);
        when(settings.vote(7L, 10L, true, user)).thenReturn(proposal);
        when(proposal.getId()).thenReturn(10L);
        when(proposal.getStatus()).thenReturn(GroupChangeProposal.Status.PENDING);
        when(settings.view(10L, user)).thenReturn(view);
        when(chats.participantUsernames(7L, user)).thenReturn(List.of("other"));

        assertEquals(true, controller.vote(7L, 10L, new VoteGroupChangeRequest(true), user).ownVote());

        var event = ArgumentCaptor.forClass(GroupChangeEvent.class);
        verify(messaging).convertAndSendToUser(eq("other"), eq("/queue/group-settings"), event.capture());
        assertNull(event.getValue().proposal().ownVote());
        assertEquals(1, event.getValue().proposal().approvals());
    }
}
