package edu.restaurant.features.auth.infrastructure.providers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.OAuth2CallbackResult;
import edu.restaurant.features.auth.application.OAuth2ProviderClientPort;
import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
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
import java.util.Map;

public class GoogleOAuth2ClientAdapter implements OAuth2ProviderClientPort {
    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final FederatedAuthProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public GoogleOAuth2ClientAdapter(
            FederatedAuthProperties properties,
            HttpClient httpClient,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.properties = properties;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public AuthProvider provider() {
        return AuthProvider.GOOGLE;
    }

    @Override
    public boolean isConfigured() {
        return properties.getGoogle().isConfigured();
    }

    @Override
    public String buildAuthorizationUrl(String state) {
        FederatedAuthProperties.OAuthClientProperties cfg = properties.getGoogle();
        return AUTH_URL
                + "?response_type=code"
                + "&client_id=" + encode(cfg.getClientId())
                + "&redirect_uri=" + encode(cfg.getCallbackUrl())
                + "&scope=" + encode("openid profile email")
                + "&prompt=select_account"
                + "&state=" + encode(state);
    }

    @Override
    public OAuth2CallbackResult exchangeCodeAndFetchProfile(String authorizationCode) {
        FederatedAuthProperties.OAuthClientProperties cfg = properties.getGoogle();
        if (!cfg.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "Google OAuth2 no está configurado en el servidor."
            );
        }

        try {
            String form = "grant_type=authorization_code"
                    + "&code=" + encode(authorizationCode)
                    + "&client_id=" + encode(cfg.getClientId())
                    + "&client_secret=" + encode(cfg.getClientSecret())
                    + "&redirect_uri=" + encode(cfg.getCallbackUrl());

            HttpRequest tokenRequest = HttpRequest.newBuilder(URI.create(TOKEN_URL))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();

            HttpResponse<String> tokenResponse = httpClient.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
            Map<String, Object> tokenData = objectMapper.readValue(tokenResponse.body(), MAP_TYPE);
            if (tokenResponse.statusCode() < 200 || tokenResponse.statusCode() >= 300) {
                throw AuthException.upstreamFailure(
                        AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                        "No se pudo intercambiar el código de autorización con Google.",
                        null
                );
            }

            String accessToken = asString(tokenData.get("access_token"));
            boolean hasIdToken = tokenData.get("id_token") != null;

            HttpRequest profileRequest = HttpRequest.newBuilder(URI.create(USERINFO_URL))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> profileResponse = httpClient.send(profileRequest, HttpResponse.BodyHandlers.ofString());
            if (profileResponse.statusCode() < 200 || profileResponse.statusCode() >= 300) {
                throw AuthException.upstreamFailure(
                        AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                        "No se pudo obtener el perfil OIDC de Google.",
                        null
                );
            }
            Map<String, Object> profile = objectMapper.readValue(profileResponse.body(), MAP_TYPE);

            String sub = asString(profile.get("sub"));
            String name = asString(profile.get("name"));
            String email = asString(profile.get("email"));
            String picture = asString(profile.get("picture"));
            boolean emailVerified = Boolean.TRUE.equals(profile.get("email_verified"));

            AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                    "google|" + sub,
                    AuthProvider.GOOGLE,
                    "OAuth 2.0 + OpenID Connect",
                    name != null ? name : "Google User",
                    email,
                    emailVerified,
                    picture,
                    AuthRole.VIEWER,
                    AuthRole.VIEWER.defaultPermissions(),
                    "https://accounts.google.com",
                    cfg.getClientId(),
                    null,
                    null,
                    Instant.now(clock)
            );
            return new OAuth2CallbackResult(principal, accessToken, hasIdToken);
        } catch (AuthException ex) {
            throw ex;
        } catch (Exception ex) {
            throw AuthException.upstreamFailure(
                    AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                    "Error al comunicarse con Google OAuth2.",
                    ex
            );
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
