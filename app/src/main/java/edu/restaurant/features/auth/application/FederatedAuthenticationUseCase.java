package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.DecodedJwtStructure;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class FederatedAuthenticationUseCase {
    private final Map<AuthProvider, OAuth2ProviderClientPort> providers;
    private final LocalJwtPort localJwtPort;
    private final FederatedJwtVerifierPort federatedJwtVerifierPort;
    private final TokenRevocationPort revocationPort;
    private final Auth0PasswordRealmPort auth0PasswordRealmPort;
    private final AuthAuditPort auditPort;
    private final Clock clock;

    public FederatedAuthenticationUseCase(
            List<OAuth2ProviderClientPort> providerClients,
            LocalJwtPort localJwtPort,
            FederatedJwtVerifierPort federatedJwtVerifierPort,
            TokenRevocationPort revocationPort,
            Auth0PasswordRealmPort auth0PasswordRealmPort,
            AuthAuditPort auditPort,
            Clock clock
    ) {
        this.providers = new EnumMap<>(AuthProvider.class);
        for (OAuth2ProviderClientPort client : providerClients) {
            this.providers.put(client.provider(), client);
        }
        this.localJwtPort = localJwtPort;
        this.federatedJwtVerifierPort = federatedJwtVerifierPort;
        this.revocationPort = revocationPort;
        this.auth0PasswordRealmPort = auth0PasswordRealmPort;
        this.auditPort = auditPort;
        this.clock = clock;
    }

    public String beginOAuth2Login(AuthProvider provider, String state) {
        OAuth2ProviderClientPort client = requireProvider(provider);
        if (!client.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "El proveedor federado " + provider.id() + " no está configurado en el servidor."
            );
        }
        return client.buildAuthorizationUrl(state);
    }

    public OAuth2CallbackResult completeOAuth2Login(AuthProvider provider, String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            throw AuthException.badRequest(AuthErrorCode.INVALID_OAUTH_STATE, "Falta el código de autorización OAuth2.");
        }
        OAuth2ProviderClientPort client = requireProvider(provider);
        OAuth2CallbackResult result = client.exchangeCodeAndFetchProfile(authorizationCode);
        String actor = result.principal().email() != null ? result.principal().email() : result.principal().subject();
        auditPort.record(new AuthAuditEntry(
                provider == AuthProvider.AUTH0 ? "AUTH0_LOGIN_SUCCESS" : "OAUTH_LOGIN_SUCCESS",
                actor,
                provider.id(),
                "/api/auth/" + provider.id() + "/callback",
                Instant.now(clock),
                Map.of("role", result.principal().role().code(), "hasIdToken", result.hasIdToken())
        ));
        return result;
    }

    public Auth0TokenExchangeResult requestAuth0Token(String role, String username, String password) {
        if (!auth0PasswordRealmPort.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "Auth0 no está configurado en el servidor."
            );
        }
        Auth0TokenExchangeResult result = (username != null && !username.isBlank())
                ? auth0PasswordRealmPort.requestPasswordRealmToken(username, password, null)
                : auth0PasswordRealmPort.requestTestRoleToken(role);

        String actor = (username != null && !username.isBlank()) ? username : ("auth0-test-" + role);
        auditPort.record(new AuthAuditEntry(
                "AUTH0_TOKEN_ISSUED",
                actor,
                AuthProvider.AUTH0.id(),
                "/api/auth/auth0/token",
                Instant.now(clock),
                Map.of("scope", result.scope() == null ? "" : result.scope())
        ));
        return result;
    }

    public AuthenticatedPrincipal authenticateBearerToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_MISSING, "Se requiere un token Bearer válido.");
        }

        DecodedJwtStructure decoded = localJwtPort.decodeStructure(rawToken);
        String alg = asString(decoded.header().get("alg"));
        String iss = asString(decoded.payload().get("iss"));

        if (federatedJwtVerifierPort.supportsToken(alg, iss)) {
            return verifyAuth0BearerToken(rawToken);
        }

        AuthenticatedPrincipal principal = localJwtPort.verify(rawToken);
        if (principal.tokenId() != null && revocationPort.isRevokedById(principal.tokenId())) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_REVOKED, "El token ha sido revocado tras cerrar sesión.");
        }
        return principal;
    }

    public AuthenticatedPrincipal verifyAuth0BearerToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_MISSING, "Se requiere un token Bearer de Auth0.");
        }
        if (!federatedJwtVerifierPort.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "El verificador Auth0 RS256 JWKS no está configurado en el servidor."
            );
        }
        if (revocationPort.isRevokedByRawToken(rawToken)) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_REVOKED, "El token de Auth0 fue revocado tras cerrar sesión.");
        }
        return federatedJwtVerifierPort.verify(rawToken);
    }

    public boolean revokeTokenAndAudit(String rawToken, String sessionAuth0Token, AuthenticatedPrincipal sessionPrincipal) {
        boolean revoked = false;
        if (rawToken != null && !rawToken.isBlank()) {
            revoked = revokeSingleToken(rawToken) || revoked;
        }
        if (sessionAuth0Token != null && !sessionAuth0Token.isBlank()) {
            revoked = revokeSingleToken(sessionAuth0Token) || revoked;
        }

        String actor = sessionPrincipal != null
                ? (sessionPrincipal.email() != null ? sessionPrincipal.email() : sessionPrincipal.subject())
                : "bearer-client";
        String provider = sessionPrincipal != null ? sessionPrincipal.provider().id() : "token";

        auditPort.record(new AuthAuditEntry(
                "LOGOUT_COMPLETED",
                actor,
                provider,
                "/api/auth/logout",
                Instant.now(clock),
                Map.of("tokenRevoked", revoked)
        ));
        return revoked;
    }

    public String buildAuth0FederatedLogoutUrl(String returnToUrl) {
        return auth0PasswordRealmPort.buildFederatedLogoutUrl(returnToUrl);
    }

    private boolean revokeSingleToken(String rawToken) {
        try {
            DecodedJwtStructure decoded = localJwtPort.decodeStructure(rawToken);
            Instant expiresAt = extractExpiry(decoded.payload().get("exp"));
            String jti = asString(decoded.payload().get("jti"));
            if (jti != null && !jti.isBlank()) {
                return revocationPort.revokeById(jti, expiresAt);
            }
            return revocationPort.revokeByRawToken(rawToken, expiresAt);
        } catch (AuthException ignored) {
            return false;
        }
    }

    private OAuth2ProviderClientPort requireProvider(AuthProvider provider) {
        OAuth2ProviderClientPort client = providers.get(provider);
        if (client == null) {
            throw AuthException.badRequest(AuthErrorCode.UNSUPPORTED_PROVIDER, "Proveedor no soportado: " + provider.id());
        }
        return client;
    }

    private static Instant extractExpiry(Object expClaim) {
        if (expClaim instanceof Number number) {
            return Instant.ofEpochSecond(number.longValue());
        }
        return null;
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
