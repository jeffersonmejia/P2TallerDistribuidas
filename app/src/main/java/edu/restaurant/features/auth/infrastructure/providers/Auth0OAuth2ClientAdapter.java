package edu.restaurant.features.auth.infrastructure.providers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.Auth0PasswordRealmPort;
import edu.restaurant.features.auth.application.Auth0TokenExchangeResult;
import edu.restaurant.features.auth.application.LocalJwtPort;
import edu.restaurant.features.auth.application.OAuth2CallbackResult;
import edu.restaurant.features.auth.application.OAuth2ProviderClientPort;
import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.DecodedJwtStructure;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public class Auth0OAuth2ClientAdapter implements OAuth2ProviderClientPort, Auth0PasswordRealmPort {
    private static final String DEFAULT_SCOPE = "openid profile email read:orders write:orders read:audit";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final FederatedAuthProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final LocalJwtPort localJwtPort;
    private final Clock clock;

    public Auth0OAuth2ClientAdapter(
            FederatedAuthProperties properties,
            HttpClient httpClient,
            ObjectMapper objectMapper,
            LocalJwtPort localJwtPort,
            Clock clock
    ) {
        this.properties = properties;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.localJwtPort = localJwtPort;
        this.clock = clock;
    }

    @Override
    public AuthProvider provider() {
        return AuthProvider.AUTH0;
    }

    @Override
    public boolean isConfigured() {
        return properties.getAuth0().isConfigured();
    }

    @Override
    public String buildAuthorizationUrl(String state) {
        FederatedAuthProperties.Auth0Properties cfg = properties.getAuth0();
        return "https://" + cfg.getDomain() + "/authorize"
                + "?response_type=code"
                + "&client_id=" + encode(cfg.getClientId())
                + "&redirect_uri=" + encode(cfg.getCallbackUrl())
                + "&scope=" + encode(DEFAULT_SCOPE)
                + "&audience=" + encode(cfg.getAudience())
                + "&prompt=login"
                + "&state=" + encode(state);
    }

    @Override
    public OAuth2CallbackResult exchangeCodeAndFetchProfile(String authorizationCode) {
        FederatedAuthProperties.Auth0Properties cfg = requireConfiguredAuth0();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("grant_type", "authorization_code");
            body.put("client_id", cfg.getClientId());
            body.put("client_secret", cfg.getClientSecret());
            body.put("code", authorizationCode);
            body.put("redirect_uri", cfg.getCallbackUrl());

            Map<String, Object> tokenData = postJson("https://" + cfg.getDomain() + "/oauth/token", body);
            String accessToken = asString(tokenData.get("access_token"));
            boolean hasIdToken = tokenData.get("id_token") != null;

            Map<String, Object> userInfo = fetchUserInfo(cfg.getDomain(), accessToken);
            DecodedJwtStructure decodedAccess = localJwtPort.decodeStructure(accessToken);
            Set<String> permissions = extractPermissions(decodedAccess.payload());
            AuthRole role = AuthRole.inferFromPermissions(permissions);

            String sub = asString(userInfo.get("sub"));
            String name = asString(userInfo.get("name"));
            if (name == null || name.isBlank()) {
                name = asString(userInfo.get("nickname"));
            }
            if (name == null || name.isBlank()) {
                name = asString(userInfo.get("email"));
            }

            AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                    sub,
                    AuthProvider.AUTH0,
                    "OpenID Connect + Auth0 RBAC (RS256 JWKS)",
                    name != null ? name : "Auth0 User",
                    asString(userInfo.get("email")),
                    Boolean.TRUE.equals(userInfo.get("email_verified")),
                    asString(userInfo.get("picture")),
                    role,
                    new ArrayList<>(permissions),
                    cfg.getIssuerBaseUrl(),
                    cfg.getAudience(),
                    null,
                    extractExpiry(decodedAccess.payload().get("exp")),
                    Instant.now(clock)
            );
            return new OAuth2CallbackResult(principal, accessToken, hasIdToken);
        } catch (AuthException ex) {
            throw ex;
        } catch (Exception ex) {
            throw AuthException.upstreamFailure(
                    AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                    "Error al completar el flujo OIDC con Auth0.",
                    ex
            );
        }
    }

    @Override
    public Auth0TokenExchangeResult requestPasswordRealmToken(String username, String password, String scope) {
        FederatedAuthProperties.Auth0Properties cfg = requireConfiguredAuth0();
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw AuthException.badRequest(
                    AuthErrorCode.INVALID_CREDENTIALS,
                    "Debes proporcionar credenciales válidas o un rol de prueba configurado."
            );
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("grant_type", "http://auth0.com/oauth/grant-type/password-realm");
        body.put("username", username);
        body.put("password", password);
        body.put("audience", cfg.getAudience());
        body.put("scope", (scope == null || scope.isBlank()) ? DEFAULT_SCOPE : scope);
        body.put("client_id", cfg.getClientId());
        body.put("client_secret", cfg.getClientSecret());
        body.put("realm", "Username-Password-Authentication");

        Map<String, Object> tokenData = postJson("https://" + cfg.getDomain() + "/oauth/token", body);
        String accessToken = asString(tokenData.get("access_token"));
        String idToken = asString(tokenData.get("id_token"));
        long expiresIn = tokenData.get("expires_in") instanceof Number n ? n.longValue() : 0L;

        DecodedJwtStructure decodedAccess = localJwtPort.decodeStructure(accessToken);
        DecodedJwtStructure decodedId = (idToken != null && !idToken.isBlank())
                ? localJwtPort.decodeStructure(idToken)
                : null;

        return new Auth0TokenExchangeResult(
                asString(tokenData.getOrDefault("token_type", "Bearer")),
                expiresIn,
                asString(tokenData.get("scope")),
                accessToken,
                idToken,
                decodedAccess,
                decodedId
        );
    }

    @Override
    public Auth0TokenExchangeResult requestTestRoleToken(String role) {
        FederatedAuthProperties.Auth0Properties cfg = requireConfiguredAuth0();
        if ("admin".equalsIgnoreCase(role)) {
            return requestPasswordRealmToken(cfg.getTestAdminEmail(), cfg.getTestAdminPassword(), DEFAULT_SCOPE);
        }
        if ("viewer".equalsIgnoreCase(role)) {
            return requestPasswordRealmToken(cfg.getTestViewerEmail(), cfg.getTestViewerPassword(), DEFAULT_SCOPE);
        }
        throw AuthException.badRequest(
                AuthErrorCode.INVALID_CREDENTIALS,
                "Rol de prueba no válido. Usa 'admin' o 'viewer'."
        );
    }

    @Override
    public String buildFederatedLogoutUrl(String returnToUrl) {
        FederatedAuthProperties.Auth0Properties cfg = properties.getAuth0();
        String targetReturn = (returnToUrl == null || returnToUrl.isBlank())
                ? properties.getAppBaseUrl()
                : returnToUrl;
        if (cfg.getDomain() == null || cfg.getDomain().isBlank()) {
            return targetReturn;
        }
        return "https://" + cfg.getDomain() + "/v2/logout"
                + "?client_id=" + encode(cfg.getClientId())
                + "&returnTo=" + encode(targetReturn);
    }

    private FederatedAuthProperties.Auth0Properties requireConfiguredAuth0() {
        FederatedAuthProperties.Auth0Properties cfg = properties.getAuth0();
        if (!cfg.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "Auth0 no está configurado en el servidor."
            );
        }
        return cfg;
    }

    private Map<String, Object> postJson(String url, Map<String, Object> payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            Map<String, Object> data = objectMapper.readValue(response.body(), MAP_TYPE);
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw AuthException.unauthorized(
                        AuthErrorCode.INVALID_CREDENTIALS,
                        "Credenciales rechazadas por Auth0."
                );
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw AuthException.upstreamFailure(
                        AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                        "Error al intercambiar tokens con Auth0.",
                        null
                );
            }
            return data;
        } catch (AuthException ex) {
            throw ex;
        } catch (Exception ex) {
            throw AuthException.upstreamFailure(
                    AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                    "No se pudo conectar con el servicio de Auth0.",
                    ex
            );
        }
    }

    private Map<String, Object> fetchUserInfo(String domain, String accessToken) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + domain + "/userinfo"))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + accessToken)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw AuthException.upstreamFailure(
                    AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                    "No se pudo obtener el perfil UserInfo de Auth0.",
                    null
            );
        }
        return objectMapper.readValue(response.body(), MAP_TYPE);
    }

    private static Set<String> extractPermissions(Map<String, Object> payload) {
        Set<String> merged = new LinkedHashSet<>();
        Object perms = payload.get("permissions");
        if (perms instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    merged.add(String.valueOf(item).trim());
                }
            }
        }
        Object scope = payload.get("scope");
        if (scope instanceof String s && !s.isBlank()) {
            for (String item : s.trim().split("\\s+")) {
                if (!item.isBlank()) {
                    merged.add(item);
                }
            }
        }
        return merged;
    }

    private static Instant extractExpiry(Object exp) {
        if (exp instanceof Number n) {
            return Instant.ofEpochSecond(n.longValue());
        }
        return null;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
