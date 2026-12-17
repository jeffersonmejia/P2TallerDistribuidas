package edu.restaurant.features.auth.infrastructure.jwt;

import edu.restaurant.features.auth.application.TokenRevocationPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryTokenRevocationAdapter implements TokenRevocationPort {
    private static final long DEFAULT_TTL_SECONDS = 3600L;

    private final Map<String, Instant> revokedEntries = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryTokenRevocationAdapter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean revokeById(String tokenId, Instant expiresAt) {
        if (tokenId == null || tokenId.isBlank()) {
            return false;
        }
        pruneExpired();
        Instant effectiveExpiry = expiresAt != null ? expiresAt : Instant.now(clock).plusSeconds(DEFAULT_TTL_SECONDS);
        revokedEntries.put("jti:" + tokenId.trim(), effectiveExpiry);
        return true;
    }

    @Override
    public boolean revokeByRawToken(String rawToken, Instant expiresAt) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        pruneExpired();
        Instant effectiveExpiry = expiresAt != null ? expiresAt : Instant.now(clock).plusSeconds(DEFAULT_TTL_SECONDS);
        revokedEntries.put("sha256:" + sha256(rawToken.trim()), effectiveExpiry);
        return true;
    }

    @Override
    public boolean isRevokedById(String tokenId) {
        if (tokenId == null || tokenId.isBlank()) {
            return false;
        }
        return isKeyRevoked("jti:" + tokenId.trim());
    }

    @Override
    public boolean isRevokedByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        return isKeyRevoked("sha256:" + sha256(rawToken.trim()));
    }

    @Override
    public int activeRevokedCount() {
        pruneExpired();
        return revokedEntries.size();
    }

    private boolean isKeyRevoked(String key) {
        Instant expiry = revokedEntries.get(key);
        if (expiry == null) {
            return false;
        }
        if (Instant.now(clock).isAfter(expiry)) {
            revokedEntries.remove(key);
            return false;
        }
        return true;
    }

    private void pruneExpired() {
        Instant now = Instant.now(clock);
        revokedEntries.entrySet().removeIf(entry -> now.isAfter(entry.getValue()));
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available", ex);
        }
    }
}
