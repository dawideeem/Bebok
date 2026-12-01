package com.socialapp.chat;

import java.time.Instant;

public record GroupCardStatus(Long userId, int yellowCards, int redCards, Instant blockedUntil) {}
