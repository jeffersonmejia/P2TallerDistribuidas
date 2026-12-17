package edu.restaurant.features.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.JwtTokenUseCase;
import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.IssuedToken;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;
import edu.restaurant.features.auth.infrastructure.jwt.HmacLocalJwtAdapter;
import edu.restaurant.features.auth.infrastructure.jwt.InMemoryAuthAuditAdapter;
import edu.restaurant.features.auth.infrastructure.jwt.InMemoryTokenRevocationAdapter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthJwtAndRevocationTest {
    private Clock fixedClock;
    private InMemoryTokenRevocationAdapter revocationAdapter;
    private JwtTokenUseCase jwtTokenUseCase;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-12-17T20:00:00Z"), ZoneOffset.UTC);
        FederatedAuthProperties properties = new FederatedAuthProperties();
        properties.getJwt().setSecret("unit-test-secret-key-at-least-32-characters-long");
        properties.getJwt().setIssuer("https://restaurant-dbms.local");
        properties.getJwt().setAudience("https://api.restaurant-dbms.local/v1");
        properties.getJwt().setExpiresInSeconds(300L);

        HmacLocalJwtAdapter jwtAdapter = new HmacLocalJwtAdapter(properties, new ObjectMapper(), fixedClock);
        revocationAdapter = new InMemoryTokenRevocationAdapter(fixedClock);
        jwtTokenUseCase = new JwtTokenUseCase(jwtAdapter, revocationAdapter, new InMemoryAuthAuditAdapter(), fixedClock);
    }

    @Test
    void issuesDecodesAndVerifiesValidHs256Jwt() {
        IssuedToken issued = jwtTokenUseCase.issueLocalToken("admin", "admin@test.local", "Admin Tester", 300L);

        assertThat(issued.tokenType()).isEqualTo("Bearer");
        assertThat(issued.decoded().header()).containsEntry("alg", "HS256");
        assertThat(issued.decoded().payload()).containsEntry("role", "admin");

        AuthenticatedPrincipal principal = jwtTokenUseCase.verifyLocalToken(issued.accessToken());
        assertThat(principal.role()).isEqualTo(AuthRole.ADMIN);
        assertThat(principal.permissions()).contains("read:orders", "write:orders", "read:audit");
    }

    @Test
    void rejectsTamperedJwtSignature() {
        IssuedToken issued = jwtTokenUseCase.issueLocalToken("viewer", null, null, 300L);
        String tampered = issued.accessToken().substring(0, issued.accessToken().length() - 4) + "AAAA";

        assertThatThrownBy(() -> jwtTokenUseCase.verifyLocalToken(tampered))
                .isInstanceOf(AuthException.class)
                .extracting(ex -> ((AuthException) ex).code())
                .isEqualTo(AuthErrorCode.TOKEN_INVALID);
    }

    @Test
    void rejectsRevokedTokenAfterLogout() {
        IssuedToken issued = jwtTokenUseCase.issueLocalToken("viewer", null, null, 300L);
        revocationAdapter.revokeById(issued.tokenId(), issued.expiresAt());

        assertThatThrownBy(() -> jwtTokenUseCase.verifyLocalToken(issued.accessToken()))
                .isInstanceOf(AuthException.class)
                .extracting(ex -> ((AuthException) ex).code())
                .isEqualTo(AuthErrorCode.TOKEN_REVOKED);
    }
}
