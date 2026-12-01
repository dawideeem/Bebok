package com.socialapp.config;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class WebSocketConfigTest {
    @Test
    void allowsOnlyTheUsersNotificationRemovalQueue() {
        var registration = mock(ChannelRegistration.class);
        new WebSocketConfig(mock(JwtHandshakeInterceptor.class), "http://localhost:4200")
                .configureClientInboundChannel(registration);
        var captor = ArgumentCaptor.forClass(ChannelInterceptor.class);
        verify(registration).interceptors(captor.capture());
        var interceptor = captor.getValue();

        var allowed = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        allowed.setDestination("/user/queue/notification-removals");
        assertNotNull(interceptor.preSend(MessageBuilder.createMessage(new byte[0], allowed.getMessageHeaders()), null));
        var cards = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        cards.setDestination("/user/queue/group-cards");
        assertNotNull(interceptor.preSend(MessageBuilder.createMessage(new byte[0], cards.getMessageHeaders()), null));

        var forbidden = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        forbidden.setDestination("/queue/notification-removals");
        assertThrows(IllegalArgumentException.class,
                () -> interceptor.preSend(MessageBuilder.createMessage(new byte[0], forbidden.getMessageHeaders()), null));
    }
}
