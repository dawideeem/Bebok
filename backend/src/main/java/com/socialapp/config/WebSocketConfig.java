package com.socialapp.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.http.server.ServerHttpRequest;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final JwtHandshakeInterceptor handshakeInterceptor;
    private final List<String> frontendOrigins;

    public WebSocketConfig(JwtHandshakeInterceptor handshakeInterceptor,
                           @Value("${app.frontend-origins}") String frontendOrigins) {
        this.handshakeInterceptor = handshakeInterceptor;
        this.frontendOrigins = FrontendOrigins.parse(frontendOrigins);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue", "/topic")
                .setHeartbeatValue(new long[]{10_000, 10_000})
                .setTaskScheduler(bebokMessageBrokerTaskScheduler());
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Bean
    public ThreadPoolTaskScheduler bebokMessageBrokerTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("bebok-ws-heartbeat-");
        return scheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        var handler = new DefaultHandshakeHandler() {
            @Override
            protected Principal determineUser(ServerHttpRequest request, WebSocketHandler wsHandler,
                                               Map<String, Object> attributes) {
                var username = (String) attributes.get("username");
                return username == null ? null : new UsernamePasswordAuthenticationToken(username, null);
            }
        };
        registry.addEndpoint("/ws")
                .addInterceptors(handshakeInterceptor)
                .setHandshakeHandler(handler)
                .setAllowedOrigins(frontendOrigins.toArray(String[]::new));
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var accessor = StompHeaderAccessor.wrap(message);
                if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                    if (accessor.getUser() == null) {
                        var sessionAttributes = accessor.getSessionAttributes();
                        var username = sessionAttributes == null
                                ? null
                                : (String) sessionAttributes.get("username");
                        if (username == null) {
                            throw new IllegalArgumentException("Wymagane logowanie");
                        }
                        accessor.setUser(new UsernamePasswordAuthenticationToken(username, null));
                    }
                    return MessageBuilder.createMessage(message.getPayload(), accessor.getMessageHeaders());
                }
                if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    var destination = accessor.getDestination();
                    if (!"/user/queue/messages".equals(destination)
                            && !"/user/queue/errors".equals(destination)
                            && !"/user/queue/notifications".equals(destination)
                            && !"/user/queue/notification-removals".equals(destination)
                            && !"/user/queue/typing".equals(destination)
                            && !"/user/queue/presence".equals(destination)
                            && !"/user/queue/group-cards".equals(destination)
                            && !"/user/queue/group-settings".equals(destination)) {
                        throw new IllegalArgumentException("Niedozwolony kanał czatu");
                    }
                }
                if (StompCommand.SEND.equals(accessor.getCommand())
                        && !"/app/chat.send".equals(accessor.getDestination())
                        && !"/app/chat.typing".equals(accessor.getDestination())
                        && !"/app/chat.scratch".equals(accessor.getDestination())
                        && !"/app/chat.active".equals(accessor.getDestination())
                        && !"/app/presence.sync".equals(accessor.getDestination())) {
                    throw new IllegalArgumentException("Niedozwolony kanał czatu");
                }
                return message;
            }
        });
    }
}
