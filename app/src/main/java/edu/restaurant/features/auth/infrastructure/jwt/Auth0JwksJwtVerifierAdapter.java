package edu.restaurant.features.auth.infrastructure.jwt;

import edu.restaurant.features.auth.application.FederatedJwtVerifierPort;
import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

public class Auth0JwksJwtVerifierAdapter implements FederatedJwtVerifierPort {
    private final FederatedAuthProperties properties;
    private volatile JwtDecoder cachedDecoder;
    private volatile String cachedSignature;

    public Auth0JwksJwtVerifierAdapter(FederatedAuthProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean isConfigured() {
        return properties.getAuth0().isJwksConfigured();
    }

    @Override
    public boolean supportsToken(String algorithm, String issuer) {
        String configuredIssuer = properties.getAuth0().getIssuerBaseUrl();
        return "RS256".equalsIgnoreCase(algorithm)
                || (!configuredIssuer.isBlank() && configuredIssuer.equals(issuer));
    }

    @Override
    public AuthenticatedPrincipal verify(String rawToken) {
        if (!isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "El verificador Auth0 RS256 JWKS no está configurado en el servidor."
            );
        }
        try {
            Jwt jwt = resolveDecoder().decode(rawToken);
            Set<String> permissions = extractPermissions(jwt);
            AuthRole role = AuthRole.inferFromPermissions(permissions);

            return new AuthenticatedPrincipal(
                    jwt.getSubject(),
                    AuthProvider.AUTH0,
                    "Auth0 RS256 JWKS",
                    jwt.getClaimAsString("name") != null ? jwt.getClaimAsString("name") : jwt.getSubject(),
                    jwt.getClaimAsString("email"),
                    Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
                    jwt.getClaimAsString("picture"),
                    role,
                    new ArrayList<>(permissions),
                    jwt.getIssuer() == null ? null : jwt.getIssuer().toString(),
                    jwt.getAudience() == null ? null : String.join(",", jwt.getAudience()),
                    jwt.getId(),
                    jwt.getExpiresAt(),
                    jwt.getIssuedAt() != null ? jwt.getIssuedAt() : Instant.now()
            );
        } catch (JwtException ex) {
            String message = ex.getMessage() != null && ex.getMessage().toLowerCase().contains("expired")
                    ? "El token de Auth0 ha expirado."
                    : "La verificación del token de Auth0 contra JWKS falló.";
            AuthErrorCode code = message.contains("expirado") ? AuthErrorCode.TOKEN_EXPIRED : AuthErrorCode.TOKEN_INVALID;
            throw AuthException.unauthorized(code, message, ex);
        }
    }

    private JwtDecoder resolveDecoder() {
        FederatedAuthProperties.Auth0Properties cfg = properties.getAuth0();
        String issuer = cfg.getIssuerBaseUrl();
        String audience = cfg.getAudience();
        String jwksUri = cfg.resolvedJwksUri();
        String signature = issuer + "|" + audience + "|" + jwksUri;

        if (cachedDecoder != null && signature.equals(cachedSignature)) {
            return cachedDecoder;
        }
        synchronized (this) {
            if (cachedDecoder != null && signature.equals(cachedSignature)) {
                return cachedDecoder;
            }
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                    .jwsAlgorithm(SignatureAlgorithm.RS256)
                    .build();
            OAuth2TokenValidator<Jwt> withIssuer = JwtValidators.createDefaultWithIssuer(issuer);
            OAuth2TokenValidator<Jwt> audienceValidator = token -> {
                if (token.getAudience() != null && token.getAudience().contains(audience)) {
                    return OAuth2TokenValidatorResult.success();
                }
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_audience", "The required Auth0 audience is missing", null)
                );
            };
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(withIssuer, audienceValidator));
            cachedDecoder = decoder;
            cachedSignature = signature;
            return decoder;
        }
    }

    private static Set<String> extractPermissions(Jwt jwt) {
        Set<String> merged = new LinkedHashSet<>();
        Object permissionsClaim = jwt.getClaim("permissions");
        if (permissionsClaim instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    merged.add(String.valueOf(item).trim());
                }
            }
        }
        String scope = jwt.getClaimAsString("scope");
        if (scope != null && !scope.isBlank()) {
            for (String item : scope.trim().split("\\s+")) {
                if (!item.isBlank()) {
                    merged.add(item);
                }
            }
        }
        return merged;
    }
}
