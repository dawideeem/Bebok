package com.socialapp.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.time.Instant;
import java.util.Optional;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, String> {
    @Override
    @EntityGraph(attributePaths = "user")
    Optional<RefreshSession> findById(String tokenHash);

    void deleteByExpiresAtBefore(Instant now);
    void deleteByUserId(Long userId);
}
