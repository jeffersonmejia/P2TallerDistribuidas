package edu.restaurant.features.auth.application;

import java.time.Instant;

public interface TokenRevocationPort {
    boolean revokeById(String tokenId, Instant expiresAt);

    boolean revokeByRawToken(String rawToken, Instant expiresAt);

    boolean isRevokedById(String tokenId);

    boolean isRevokedByRawToken(String rawToken);

    int activeRevokedCount();
}
