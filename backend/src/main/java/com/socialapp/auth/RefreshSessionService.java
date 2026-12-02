package com.socialapp.auth;

import com.socialapp.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class RefreshSessionService {
    public static final Duration LIFETIME = Duration.ofDays(30);
    private final SecureRandom random = new SecureRandom();
    private final RefreshSessionRepository sessions;

    public RefreshSessionService(RefreshSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Transactional
    public String create(UserAccount user, String previousToken) {
        revoke(previousToken);
        var now = Instant.now();
        sessions.deleteByExpiresAtBefore(now);
        var bytes = new byte[32];
        random.nextBytes(bytes);
        var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.save(new RefreshSession(hash(token), user, now.plus(LIFETIME)));
        return token;
    }

    @Transactional(readOnly = true)
    public Optional<UserAccount> findUser(String token) {
        if (!isValidTokenFormat(token)) {
            return Optional.empty();
        }
        return sessions.findById(hash(token))
                .filter(session -> session.getExpiresAt().isAfter(Instant.now()))
                .map(RefreshSession::getUser);
    }

    @Transactional
    public void revoke(String token) {
        if (isValidTokenFormat(token)) {
            sessions.deleteById(hash(token));
        }
    }

    @Transactional
    public void revokeAll(UserAccount user) {
        sessions.deleteByUserId(user.getId());
    }

    private boolean isValidTokenFormat(String token) {
        return token != null && token.matches("[A-Za-z0-9_-]{43}");
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
