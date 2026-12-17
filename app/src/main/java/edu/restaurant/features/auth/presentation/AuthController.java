package edu.restaurant.features.auth.presentation;

import edu.restaurant.features.auth.application.Auth0TokenExchangeResult;
import edu.restaurant.features.auth.application.AuthProviderStatusSnapshot;
import edu.restaurant.features.auth.application.AuthStatusUseCase;
import edu.restaurant.features.auth.application.FederatedAuthenticationUseCase;
import edu.restaurant.features.auth.application.JwtTokenUseCase;
import edu.restaurant.features.auth.application.OAuth2CallbackResult;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.DecodedJwtStructure;
import edu.restaurant.features.auth.domain.IssuedToken;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;
import edu.restaurant.features.auth.infrastructure.security.FederatedSessionAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final FederatedAuthenticationUseCase federatedAuthUseCase;
    private final JwtTokenUseCase jwtTokenUseCase;
    private final AuthStatusUseCase authStatusUseCase;
    private final FederatedAuthProperties properties;

    public AuthController(
            FederatedAuthenticationUseCase federatedAuthUseCase,
            JwtTokenUseCase jwtTokenUseCase,
            AuthStatusUseCase authStatusUseCase,
            FederatedAuthProperties properties
    ) {
        this.federatedAuthUseCase = federatedAuthUseCase;
        this.jwtTokenUseCase = jwtTokenUseCase;
        this.authStatusUseCase = authStatusUseCase;
        this.properties = properties;
    }

    @GetMapping("/status")
    public Map<String, Object> status(Authentication authentication) {
        AuthenticatedPrincipal principal = extractPrincipal(authentication);
        AuthProviderStatusSnapshot providers = authStatusUseCase.providerStatus();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", principal != null);
        body.put("user", principal);
        body.put("providers", Map.of(
                "localJwt", providers.localJwtConfigured(),
                "google", providers.googleConfigured(),
                "github", providers.githubConfigured(),
                "auth0", providers.auth0Configured()
        ));
        Map<String, Object> auth0Meta = new LinkedHashMap<>();
        auth0Meta.put("domain", providers.auth0Domain());
        auth0Meta.put("audience", providers.auth0Audience());
        auth0Meta.put("jwksUri", providers.auth0JwksUri());
        body.put("auth0Metadata", auth0Meta);
        body.put("localJwtMetadata", Map.of(
                "issuer", providers.localJwtIssuer(),
                "audience", providers.localJwtAudience()
        ));
        body.put("revokedTokenCount", authStatusUseCase.revokedTokenCount());
        return body;
    }

    @GetMapping("/{provider}")
    public ResponseEntity<Void> startOAuth2Login(@PathVariable String provider, HttpServletRequest request) {
        AuthProvider authProvider = AuthProvider.fromId(provider);
        byte[] stateBytes = new byte[16];
        RANDOM.nextBytes(stateBytes);
        String state = HexFormat.of().formatHex(stateBytes);

        HttpSession session = request.getSession(true);
        session.setAttribute(FederatedSessionAuthenticationFilter.SESSION_OAUTH_STATE_PREFIX + authProvider.id(), state);

        String authorizationUrl = federatedAuthUseCase.beginOAuth2Login(authProvider, state);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(authorizationUrl))
                .build();
    }

    @GetMapping("/{provider}/callback")
    public ResponseEntity<Void> handleOAuth2Callback(
            @PathVariable String provider,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @RequestParam(name = "error_description", required = false) String errorDescription,
            HttpServletRequest request
    ) {
        String frontendSecurityUrl = properties.getAppBaseUrl() + "/security";
        if (error != null && !error.isBlank()) {
            String message = (errorDescription != null && !errorDescription.isBlank()) ? errorDescription : error;
            return redirectTo(frontendSecurityUrl + "?authError=" + encode(message));
        }

        AuthProvider authProvider = AuthProvider.fromId(provider);
        HttpSession session = request.getSession(false);
        String stateKey = FederatedSessionAuthenticationFilter.SESSION_OAUTH_STATE_PREFIX + authProvider.id();
        String expectedState = session != null ? (String) session.getAttribute(stateKey) : null;
        if (session != null) {
            session.removeAttribute(stateKey);
        }

        if (code == null || code.isBlank() || state == null || !state.equals(expectedState)) {
            return redirectTo(frontendSecurityUrl + "?authError=invalid_oauth_state");
        }

        try {
            OAuth2CallbackResult result = federatedAuthUseCase.completeOAuth2Login(authProvider, code);
            HttpSession activeSession = request.getSession(true);
            activeSession.setAttribute(FederatedSessionAuthenticationFilter.SESSION_PRINCIPAL_KEY, result.principal());
            if (authProvider == AuthProvider.AUTH0 && result.providerAccessToken() != null) {
                activeSession.setAttribute(
                        FederatedSessionAuthenticationFilter.SESSION_AUTH0_ACCESS_TOKEN_KEY,
                        result.providerAccessToken()
                );
            }
            return redirectTo(frontendSecurityUrl + "?login=" + encode(authProvider.id()));
        } catch (Exception ex) {
            return redirectTo(frontendSecurityUrl + "?authError=" + encode(ex.getMessage()));
        }
    }

    @PostMapping("/auth0/token")
    public Auth0TokenExchangeResult requestAuth0Token(@RequestBody(required = false) Auth0TokenRequest request) {
        String role = request == null ? null : request.role();
        String username = request == null ? null : request.username();
        String password = request == null ? null : request.password();
        return federatedAuthUseCase.requestAuth0Token(role, username, password);
    }

    @PostMapping("/jwt/issue")
    public Map<String, Object> issueLocalJwt(@RequestBody(required = false) IssueJwtRequest request) {
        String role = request == null ? "viewer" : request.role();
        String email = request == null ? null : request.email();
        String name = request == null ? null : request.name();
        Long expiresInSeconds = request == null ? null : request.expiresInSeconds();

        IssuedToken issued = jwtTokenUseCase.issueLocalToken(role, email, name, expiresInSeconds);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("tokenType", issued.tokenType());
        response.put("accessToken", issued.accessToken());
        response.put("jti", issued.tokenId());
        response.put("expiresAt", issued.expiresAt());
        response.put("decoded", issued.decoded());
        return response;
    }

    @PostMapping("/jwt/decode")
    public Map<String, Object> decodeJwt(
            @RequestBody(required = false) TokenInspectRequest request,
            HttpServletRequest httpRequest
    ) {
        String rawToken = resolveToken(request, httpRequest);
        DecodedJwtStructure decoded = jwtTokenUseCase.decodeToken(rawToken);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("validStructure", true);
        response.put("warning", "La decodificación solo inspecciona segmentos Base64URL; NO verifica la firma criptográfica.");
        response.put("decoded", decoded);
        return response;
    }

    @PostMapping("/jwt/verify")
    public Map<String, Object> verifyLocalJwt(
            @RequestBody(required = false) TokenInspectRequest request,
            HttpServletRequest httpRequest
    ) {
        String rawToken = resolveToken(request, httpRequest);
        AuthenticatedPrincipal principal = jwtTokenUseCase.verifyLocalToken(rawToken);
        DecodedJwtStructure decoded = jwtTokenUseCase.decodeToken(rawToken);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("valid", true);
        response.put("checkedClaims", List.of("signature(HS256)", "exp", "iss", "aud", "sub", "iat", "jti(not_revoked)"));
        response.put("header", decoded.header());
        response.put("payload", decoded.payload());
        response.put("principal", principal);
        return response;
    }

    @PostMapping("/logout")
    public Map<String, Object> logoutPost(
            @RequestBody(required = false) TokenInspectRequest request,
            HttpServletRequest httpRequest,
            Authentication authentication
    ) {
        return performLogout(resolveToken(request, httpRequest), httpRequest, authentication);
    }

    @GetMapping("/logout")
    public ResponseEntity<?> logoutGet(
            @RequestParam(defaultValue = "false") boolean federated,
            HttpServletRequest httpRequest,
            Authentication authentication
    ) {
        AuthenticatedPrincipal principal = extractPrincipal(authentication);
        Map<String, Object> result = performLogout(extractBearer(httpRequest), httpRequest, authentication);
        if (federated && principal != null && principal.provider() == AuthProvider.AUTH0) {
            return redirectTo(federatedAuthUseCase.buildAuth0FederatedLogoutUrl(properties.getAppBaseUrl() + "/security?loggedOut=true"));
        }
        return ResponseEntity.ok(result);
    }

    private Map<String, Object> performLogout(
            String bearerToken,
            HttpServletRequest httpRequest,
            Authentication authentication
    ) {
        HttpSession session = httpRequest.getSession(false);
        String sessionAuth0Token = session != null
                ? (String) session.getAttribute(FederatedSessionAuthenticationFilter.SESSION_AUTH0_ACCESS_TOKEN_KEY)
                : null;
        AuthenticatedPrincipal principal = extractPrincipal(authentication);
        if (principal == null && session != null) {
            Object stored = session.getAttribute(FederatedSessionAuthenticationFilter.SESSION_PRINCIPAL_KEY);
            if (stored instanceof AuthenticatedPrincipal storedPrincipal) {
                principal = storedPrincipal;
            }
        }

        boolean tokenRevoked = federatedAuthUseCase.revokeTokenAndAudit(bearerToken, sessionAuth0Token, principal);
        if (session != null) {
            session.invalidate();
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("loggedOut", true);
        response.put("sessionDestroyed", true);
        response.put("tokenRevoked", tokenRevoked);
        response.put("message", "Sesión cerrada y token revocado correctamente.");
        return response;
    }

    private static AuthenticatedPrincipal extractPrincipal(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedPrincipal principal) {
            return principal;
        }
        return null;
    }

    private static String resolveToken(TokenInspectRequest request, HttpServletRequest httpRequest) {
        if (request != null && request.token() != null && !request.token().isBlank()) {
            return request.token().trim();
        }
        return extractBearer(httpRequest);
    }

    private static String extractBearer(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return header.substring(7).trim();
        }
        return null;
    }

    private static ResponseEntity<Void> redirectTo(String location) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(location)).build();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
