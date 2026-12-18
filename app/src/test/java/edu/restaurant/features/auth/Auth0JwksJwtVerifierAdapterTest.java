package edu.restaurant.features.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;
import edu.restaurant.features.auth.infrastructure.jwt.Auth0JwksJwtVerifierAdapter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class Auth0JwksJwtVerifierAdapterTest {
    private HttpServer jwksServer;

    @AfterEach
    void tearDown() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    void verifiesValidRs256TokenAgainstJwksAndInfersAdminRoleFromPermissions() throws Exception {
        RSAKey rsaKey = new RSAKeyGenerator(2048).keyID("test-kid-1").generate();
        String issuerUrl = startJwksServer(new JWKSet(rsaKey.toPublicJWK()).toString());

        FederatedAuthProperties props = buildProps(issuerUrl, "https://api.restaurant.local/v1");
        Auth0JwksJwtVerifierAdapter adapter = new Auth0JwksJwtVerifierAdapter(props);

        String token = signToken(
                rsaKey,
                issuerUrl,
                "https://api.restaurant.local/v1",
                Instant.now().plusSeconds(300),
                List.of("read:orders", "read:audit")
        );

        AuthenticatedPrincipal principal = adapter.verify(token);
        assertEquals("auth0|user-1", principal.subject());
        assertEquals(AuthRole.ADMIN, principal.role());
        assertTrue(principal.permissions().contains("read:audit"));
    }

    @Test
    void rejectsExpiredRs256TokenWithTokenExpiredCode() throws Exception {
        RSAKey rsaKey = new RSAKeyGenerator(2048).keyID("test-kid-2").generate();
        String issuerUrl = startJwksServer(new JWKSet(rsaKey.toPublicJWK()).toString());

        Auth0JwksJwtVerifierAdapter adapter = new Auth0JwksJwtVerifierAdapter(
                buildProps(issuerUrl, "https://api.restaurant.local/v1")
        );

        String expiredToken = signToken(
                rsaKey,
                issuerUrl,
                "https://api.restaurant.local/v1",
                Instant.now().minusSeconds(300),
                List.of("read:orders")
        );

        AuthException ex = assertThrows(AuthException.class, () -> adapter.verify(expiredToken));
        assertEquals(AuthErrorCode.TOKEN_EXPIRED, ex.code());
    }

    @Test
    void rejectsTokenWithWrongAudienceOrUnconfiguredJwks() throws Exception {
        RSAKey rsaKey = new RSAKeyGenerator(2048).keyID("test-kid-3").generate();
        String issuerUrl = startJwksServer(new JWKSet(rsaKey.toPublicJWK()).toString());

        Auth0JwksJwtVerifierAdapter adapter = new Auth0JwksJwtVerifierAdapter(
                buildProps(issuerUrl, "https://api.restaurant.local/v1")
        );

        String wrongAudToken = signToken(
                rsaKey,
                issuerUrl,
                "https://wrong-audience.local",
                Instant.now().plusSeconds(300),
                List.of("read:orders")
        );

        AuthException invalidEx = assertThrows(AuthException.class, () -> adapter.verify(wrongAudToken));
        assertEquals(AuthErrorCode.TOKEN_INVALID, invalidEx.code());

        Auth0JwksJwtVerifierAdapter unconfigured = new Auth0JwksJwtVerifierAdapter(new FederatedAuthProperties());
        AuthException uncfgEx = assertThrows(AuthException.class, () -> unconfigured.verify(wrongAudToken));
        assertEquals(AuthErrorCode.PROVIDER_NOT_CONFIGURED, uncfgEx.code());
    }

    private String startJwksServer(String jwksJson) throws Exception {
        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/.well-known/jwks.json", exchange -> {
            byte[] body = jwksJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        jwksServer.start();
        return "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/";
    }

    private static FederatedAuthProperties buildProps(String issuerBaseUrl, String audience) {
        FederatedAuthProperties props = new FederatedAuthProperties();
        props.getAuth0().setIssuerBaseUrl(issuerBaseUrl);
        props.getAuth0().setAudience(audience);
        return props;
    }

    private static String signToken(
            RSAKey rsaKey,
            String issuer,
            String audience,
            Instant expiresAt,
            List<String> permissions
    ) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("auth0|user-1")
                .issuer(issuer)
                .audience(audience)
                .issueTime(Date.from(expiresAt.minusSeconds(300)))
                .expirationTime(Date.from(expiresAt))
                .claim("name", "Auth0 Test User")
                .claim("email", "auth0@test.local")
                .claim("email_verified", true)
                .claim("permissions", permissions)
                .build();
        SignedJWT signed = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.getKeyID()).build(),
                claims
        );
        signed.sign(new RSASSASigner(rsaKey));
        return signed.serialize();
    }
}
