package edu.restaurant.features.auth.domain;

import java.util.Locale;

public enum AuthProvider {
    GOOGLE("google"),
    GITHUB("github"),
    AUTH0("auth0"),
    LOCAL_JWT("local-jwt");

    private final String id;

    AuthProvider(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static AuthProvider fromId(String value) {
        if (value == null || value.isBlank()) {
            throw AuthException.badRequest(AuthErrorCode.UNSUPPORTED_PROVIDER, "El proveedor de autenticación es obligatorio.");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (AuthProvider provider : values()) {
            if (provider.id.equals(normalized)) {
                return provider;
            }
        }
        throw AuthException.badRequest(AuthErrorCode.UNSUPPORTED_PROVIDER, "Proveedor de autenticación no soportado.");
    }
}
