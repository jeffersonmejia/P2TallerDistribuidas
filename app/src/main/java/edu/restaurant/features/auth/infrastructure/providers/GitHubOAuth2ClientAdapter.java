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
import java.util.List;
import java.util.Map;

public class GitHubOAuth2ClientAdapter implements OAuth2ProviderClientPort {
    private static final String AUTH_URL = "https://github.com/login/oauth/authorize";
    private static final String TOKEN_URL = "https://github.com/login/oauth/access_token";
    private static final String USER_URL = "https://api.github.com/user";
    private static final String EMAILS_URL = "https://api.github.com/user/emails";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<Map<String, Object>>> LIST_MAP_TYPE = new TypeReference<>() {};

    private final FederatedAuthProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public GitHubOAuth2ClientAdapter(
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
        return AuthProvider.GITHUB;
    }

    @Override
    public boolean isConfigured() {
        return properties.getGithub().isConfigured();
    }

    @Override
    public String buildAuthorizationUrl(String state) {
        FederatedAuthProperties.OAuthClientProperties cfg = properties.getGithub();
        return AUTH_URL
                + "?client_id=" + encode(cfg.getClientId())
                + "&redirect_uri=" + encode(cfg.getCallbackUrl())
                + "&scope=" + encode("read:user user:email")
                + "&prompt=select_account"
                + "&state=" + encode(state);
    }

    @Override
    public OAuth2CallbackResult exchangeCodeAndFetchProfile(String authorizationCode) {
        FederatedAuthProperties.OAuthClientProperties cfg = properties.getGithub();
        if (!cfg.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "GitHub OAuth2 no está configurado en el servidor."
            );
        }

        try {
            String form = "client_id=" + encode(cfg.getClientId())
                    + "&client_secret=" + encode(cfg.getClientSecret())
                    + "&code=" + encode(authorizationCode)
                    + "&redirect_uri=" + encode(cfg.getCallbackUrl());

            HttpRequest tokenRequest = HttpRequest.newBuilder(URI.create(TOKEN_URL))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();

            HttpResponse<String> tokenResponse = httpClient.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
            Map<String, Object> tokenData = objectMapper.readValue(tokenResponse.body(), MAP_TYPE);
            String accessToken = asString(tokenData.get("access_token"));
            if (tokenResponse.statusCode() < 200 || tokenResponse.statusCode() >= 300 || accessToken == null || accessToken.isBlank()) {
                throw AuthException.upstreamFailure(
                        AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                        "No se pudo intercambiar el código de autorización con GitHub.",
                        null
                );
            }

            HttpRequest userRequest = HttpRequest.newBuilder(URI.create(USER_URL))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "restaurant-dbms-federated-auth")
                    .GET()
                    .build();

            HttpResponse<String> userResponse = httpClient.send(userRequest, HttpResponse.BodyHandlers.ofString());
            if (userResponse.statusCode() < 200 || userResponse.statusCode() >= 300) {
                throw AuthException.upstreamFailure(
                        AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                        "No se pudo consultar el perfil del usuario en GitHub API.",
                        null
                );
            }
            Map<String, Object> apiUser = objectMapper.readValue(userResponse.body(), MAP_TYPE);

            String email = asString(apiUser.get("email"));
            boolean emailVerified = email != null && !email.isBlank();
            if (email == null || email.isBlank()) {
                EmailResolution resolved = fetchPrimaryEmail(accessToken);
                email = resolved.email();
                emailVerified = resolved.verified();
            }

            String id = asString(apiUser.get("id"));
            String login = asString(apiUser.get("login"));
            String name = asString(apiUser.get("name"));
            String avatarUrl = asString(apiUser.get("avatar_url"));

            AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                    "github|" + id,
                    AuthProvider.GITHUB,
                    "OAuth 2.0 (GitHub REST API)",
                    (name != null && !name.isBlank()) ? name : (login != null ? login : "GitHub User"),
                    email,
                    emailVerified,
                    avatarUrl,
                    AuthRole.VIEWER,
                    AuthRole.VIEWER.defaultPermissions(),
                    "https://github.com",
                    cfg.getClientId(),
                    null,
                    null,
                    Instant.now(clock)
            );
            return new OAuth2CallbackResult(principal, accessToken, false);
        } catch (AuthException ex) {
            throw ex;
        } catch (Exception ex) {
            throw AuthException.upstreamFailure(
                    AuthErrorCode.PROVIDER_EXCHANGE_FAILED,
                    "Error al comunicarse con GitHub OAuth2.",
                    ex
            );
        }
    }

    private EmailResolution fetchPrimaryEmail(String accessToken) {
        try {
            HttpRequest emailsRequest = HttpRequest.newBuilder(URI.create(EMAILS_URL))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "restaurant-dbms-federated-auth")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(emailsRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return new EmailResolution(null, false);
            }
            List<Map<String, Object>> emails = objectMapper.readValue(response.body(), LIST_MAP_TYPE);
            for (Map<String, Object> entry : emails) {
                if (Boolean.TRUE.equals(entry.get("primary")) && Boolean.TRUE.equals(entry.get("verified"))) {
                    return new EmailResolution(asString(entry.get("email")), true);
                }
            }
            for (Map<String, Object> entry : emails) {
                if (Boolean.TRUE.equals(entry.get("verified"))) {
                    return new EmailResolution(asString(entry.get("email")), true);
                }
            }
            if (!emails.isEmpty()) {
                return new EmailResolution(asString(emails.getFirst().get("email")), false);
            }
        } catch (Exception ignored) {
            // Email lookup is best-effort when GitHub email is private.
        }
        return new EmailResolution(null, false);
    }

    private record EmailResolution(String email, boolean verified) {
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
