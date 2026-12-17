package edu.restaurant.features.auth.infrastructure.jwt;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.IssueLocalTokenCommand;
import edu.restaurant.features.auth.application.LocalJwtPort;
import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.DecodedJwtStructure;
import edu.restaurant.features.auth.domain.IssuedToken;
import edu.restaurant.features.auth.domain.TokenClaimsValidator;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class HmacLocalJwtAdapter implements LocalJwtPort {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final FederatedAuthProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public HmacLocalJwtAdapter(FederatedAuthProperties properties, ObjectMapper objectMapper, Clock clock) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public boolean isConfigured() {
        return properties.getJwt().isConfigured();
    }

    @Override
    public IssuedToken issue(IssueLocalTokenCommand command) {
        FederatedAuthProperties.JwtProperties cfg = requireConfiguredJwt();
        Instant now = Instant.now(clock);
        long ttlSeconds = (command.expiresInSeconds() != null && command.expiresInSeconds() > 0)
                ? command.expiresInSeconds()
                : cfg.getExpiresInSeconds();
        Instant expiresAt = now.plusSeconds(ttlSeconds);
        String tokenId = UUID.randomUUID().toString();
        AuthRole role = command.role() == null ? AuthRole.VIEWER : command.role();
        List<String> permissions = (command.permissions() == null || command.permissions().isEmpty())
                ? role.defaultPermissions()
                : List.copyOf(command.permissions());

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", command.subject());
        payload.put("iss", cfg.getIssuer());
        payload.put("aud", cfg.getAudience());
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());
        payload.put("jti", tokenId);
        payload.put("email", command.email());
        payload.put("name", command.name());
        payload.put("role", role.code());
        payload.put("permissions", permissions);
        payload.put("scope", String.join(" ", permissions));
        payload.put("provider", AuthProvider.LOCAL_JWT.id());

        String headerEncoded = encodeJson(header);
        String payloadEncoded = encodeJson(payload);
        String signingInput = headerEncoded + "." + payloadEncoded;
        String signatureEncoded = signHmacSha256(signingInput, cfg.getSecret());
        String rawToken = signingInput + "." + signatureEncoded;

        return new IssuedToken(rawToken, "Bearer", tokenId, expiresAt, decodeStructure(rawToken));
    }

    @Override
    public DecodedJwtStructure decodeStructure(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_MISSING, "El token JWT es obligatorio.");
        }
        String[] parts = rawToken.trim().split("\\.", -1);
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw AuthException.unauthorized(
                    AuthErrorCode.TOKEN_MALFORMED,
                    "JWT malformado: se esperan exactamente 3 segmentos Base64URL (Header.Payload.Signature)."
            );
        }

        Map<String, Object> header = decodeJsonSegment(parts[0]);
        Map<String, Object> payload = decodeJsonSegment(parts[1]);
        return new DecodedJwtStructure(header, payload, parts[2], parts[0], parts[1], parts[2]);
    }

    @Override
    public AuthenticatedPrincipal verify(String rawToken) {
        FederatedAuthProperties.JwtProperties cfg = requireConfiguredJwt();
        DecodedJwtStructure decoded = decodeStructure(rawToken);

        String alg = asString(decoded.header().get("alg"));
        if (!"HS256".equals(alg)) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_INVALID, "Algoritmo JWT no soportado para verificación local.");
        }

        String signingInput = decoded.headerBase64Url() + "." + decoded.payloadBase64Url();
        String expectedSignature = signHmacSha256(signingInput, cfg.getSecret());
        boolean signatureMatches = MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                decoded.signatureBase64Url().getBytes(StandardCharsets.UTF_8)
        );
        if (!signatureMatches) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_INVALID, "La firma criptográfica del token JWT no es válida.");
        }

        Map<String, Object> payload = decoded.payload();
        String subject = asString(payload.get("sub"));
        String issuer = asString(payload.get("iss"));
        Object audienceClaim = payload.get("aud");
        Long iat = asLong(payload.get("iat"));
        Long exp = asLong(payload.get("exp"));

        TokenClaimsValidator.validateStandardClaims(
                subject,
                issuer,
                audienceClaim,
                iat,
                exp,
                cfg.getIssuer(),
                cfg.getAudience(),
                clock
        );

        Set<String> permissions = extractPermissions(payload);
        AuthRole role = payload.get("role") != null
                ? AuthRole.fromCode(asString(payload.get("role")))
                : AuthRole.inferFromPermissions(permissions);

        return new AuthenticatedPrincipal(
                subject,
                AuthProvider.LOCAL_JWT,
                "Local JWT (HS256)",
                asString(payload.getOrDefault("name", subject)),
                asString(payload.get("email")),
                true,
                null,
                role,
                new ArrayList<>(permissions),
                issuer,
                asString(audienceClaim),
                asString(payload.get("jti")),
                Instant.ofEpochSecond(exp),
                Instant.ofEpochSecond(iat)
        );
    }

    private FederatedAuthProperties.JwtProperties requireConfiguredJwt() {
        FederatedAuthProperties.JwtProperties cfg = properties.getJwt();
        if (!cfg.isConfigured()) {
            throw AuthException.serviceUnavailable(
                    AuthErrorCode.PROVIDER_NOT_CONFIGURED,
                    "JWT_SECRET debe configurarse con al menos 16 caracteres para emitir o verificar JWT locales."
            );
        }
        return cfg;
    }

    private String encodeJson(Map<String, Object> data) {
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(data);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        } catch (Exception ex) {
            throw AuthException.badRequest(AuthErrorCode.TOKEN_MALFORMED, "No se pudo serializar el token JWT.");
        }
    }

    private Map<String, Object> decodeJsonSegment(String base64Url) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(base64Url);
            return objectMapper.readValue(decoded, MAP_TYPE);
        } catch (Exception ex) {
            throw AuthException.unauthorized(
                    AuthErrorCode.TOKEN_MALFORMED,
                    "JWT malformado: el encabezado o payload no contiene JSON Base64URL válido.",
                    ex
            );
        }
    }

    private static String signHmacSha256(String signingInput, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] signature = mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to sign HS256 JWT", ex);
        }
    }

    private static Set<String> extractPermissions(Map<String, Object> payload) {
        Set<String> merged = new LinkedHashSet<>();
        Object permsClaim = payload.get("permissions");
        if (permsClaim instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    merged.add(String.valueOf(item).trim());
                }
            }
        }
        Object scopeClaim = payload.get("scope");
        if (scopeClaim instanceof String scope && !scope.isBlank()) {
            for (String item : scope.trim().split("\\s+")) {
                if (!item.isBlank()) {
                    merged.add(item);
                }
            }
        }
        return merged;
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return null;
    }
}
