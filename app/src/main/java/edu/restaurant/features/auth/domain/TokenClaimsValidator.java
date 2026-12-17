package edu.restaurant.features.auth.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;

public final class TokenClaimsValidator {
    private static final long MAX_CLOCK_SKEW_SECONDS = 60L;

    private TokenClaimsValidator() {
    }

    public static void validateStandardClaims(
            String subject,
            String issuer,
            Object audienceClaim,
            Long issuedAtEpochSeconds,
            Long expiresAtEpochSeconds,
            String expectedIssuer,
            String expectedAudience,
            Clock clock
    ) {
        if (subject == null || subject.isBlank()) {
            throw AuthException.unauthorized(AuthErrorCode.INVALID_CLAIM, "El token no contiene un claim 'sub' válido.");
        }
        if (expectedIssuer != null && !expectedIssuer.isBlank() && !expectedIssuer.equals(issuer)) {
            throw AuthException.unauthorized(AuthErrorCode.INVALID_CLAIM, "El emisor (iss) del token no es válido.");
        }
        if (expectedAudience != null && !expectedAudience.isBlank() && !matchesAudience(audienceClaim, expectedAudience)) {
            throw AuthException.unauthorized(AuthErrorCode.INVALID_CLAIM, "La audiencia (aud) del token no coincide.");
        }
        long nowSeconds = Instant.now(clock).getEpochSecond();
        if (issuedAtEpochSeconds == null || issuedAtEpochSeconds > nowSeconds + MAX_CLOCK_SKEW_SECONDS) {
            throw AuthException.unauthorized(AuthErrorCode.INVALID_CLAIM, "El claim 'iat' del token es inválido o futuro.");
        }
        if (expiresAtEpochSeconds == null || expiresAtEpochSeconds <= nowSeconds) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_EXPIRED, "El token ha expirado.");
        }
    }

    private static boolean matchesAudience(Object audienceClaim, String expectedAudience) {
        if (audienceClaim instanceof String single) {
            return expectedAudience.equals(single);
        }
        if (audienceClaim instanceof Collection<?> collection) {
            return collection.stream().anyMatch(item -> expectedAudience.equals(String.valueOf(item)));
        }
        return false;
    }
}
