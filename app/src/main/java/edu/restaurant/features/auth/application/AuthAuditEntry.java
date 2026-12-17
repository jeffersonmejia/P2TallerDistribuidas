package edu.restaurant.features.auth.application;

import java.time.Instant;
import java.util.Map;

public record AuthAuditEntry(
        String action,
        String actor,
        String provider,
        String resource,
        Instant occurredAt,
        Map<String, Object> metadata
) {
    public AuthAuditEntry {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
