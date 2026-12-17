package edu.restaurant.features.auth.domain;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

public record AuthenticatedPrincipal(
        String subject,
        AuthProvider provider,
        String protocol,
        String name,
        String email,
        boolean emailVerified,
        String picture,
        AuthRole role,
        List<String> permissions,
        String issuer,
        String audience,
        String tokenId,
        Instant expiresAt,
        Instant authenticatedAt
) implements Serializable {
    public AuthenticatedPrincipal {
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }

    public boolean hasPermission(String permission) {
        return permission != null && permissions.contains(permission);
    }
}
