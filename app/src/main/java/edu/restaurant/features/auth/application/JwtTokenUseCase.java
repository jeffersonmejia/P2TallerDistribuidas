package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthErrorCode;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.DecodedJwtStructure;
import edu.restaurant.features.auth.domain.IssuedToken;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;

public class JwtTokenUseCase {
    private final LocalJwtPort localJwtPort;
    private final TokenRevocationPort revocationPort;
    private final AuthAuditPort auditPort;
    private final Clock clock;

    public JwtTokenUseCase(
            LocalJwtPort localJwtPort,
            TokenRevocationPort revocationPort,
            AuthAuditPort auditPort,
            Clock clock
    ) {
        this.localJwtPort = localJwtPort;
        this.revocationPort = revocationPort;
        this.auditPort = auditPort;
        this.clock = clock;
    }

    public IssuedToken issueLocalToken(String rawRole, String email, String name, Long expiresInSeconds) {
        AuthRole role = AuthRole.fromCode(rawRole);
        String resolvedEmail = (email == null || email.isBlank())
                ? role.code() + "@restaurant-dbms.local"
                : email.trim();
        String resolvedName = (name == null || name.isBlank())
                ? (role == AuthRole.ADMIN ? "Restaurant Local Admin" : "Restaurant Local Viewer")
                : name.trim();
        String subject = "local|" + role.code() + "-" + Instant.now(clock).toEpochMilli();

        IssuedToken issued = localJwtPort.issue(new IssueLocalTokenCommand(
                subject,
                resolvedEmail,
                resolvedName,
                role,
                role.defaultPermissions(),
                expiresInSeconds
        ));

        auditPort.record(new AuthAuditEntry(
                "LOCAL_JWT_ISSUED",
                resolvedEmail,
                AuthProvider.LOCAL_JWT.id(),
                "/api/auth/jwt/issue",
                Instant.now(clock),
                Map.of("role", role.code(), "jti", issued.tokenId())
        ));
        return issued;
    }

    public DecodedJwtStructure decodeToken(String rawToken) {
        return localJwtPort.decodeStructure(rawToken);
    }

    public AuthenticatedPrincipal verifyLocalToken(String rawToken) {
        AuthenticatedPrincipal principal = localJwtPort.verify(rawToken);
        if (principal.tokenId() != null && revocationPort.isRevokedById(principal.tokenId())) {
            throw AuthException.unauthorized(AuthErrorCode.TOKEN_REVOKED, "El token ha sido revocado tras cerrar sesión.");
        }
        return principal;
    }
}
