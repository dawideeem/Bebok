package com.socialapp.config;

import com.socialapp.auth.JwtAuthenticationFilter;
import com.socialapp.auth.JwtTokenProvider;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor {
    private final JwtTokenProvider tokens;

    public JwtHandshakeInterceptor(JwtTokenProvider tokens) {
        this.tokens = tokens;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        var cookieHeader = request.getHeaders().getFirst(HttpHeaders.COOKIE);
        if (cookieHeader == null) {
            return false;
        }
        for (var cookie : cookieHeader.split(";")) {
            var pair = cookie.trim().split("=", 2);
            if (pair.length == 2 && JwtAuthenticationFilter.COOKIE_NAME.equals(pair[0])) {
                try {
                    attributes.put("username", tokens.readUsername(pair[1]));
                    return true;
                } catch (JwtException | IllegalArgumentException exception) {
                    return false;
                }
            }
        }
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
    }
}
