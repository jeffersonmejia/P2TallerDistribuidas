package edu.restaurant.features.auth.application;

import java.util.List;

public class AuthStatusUseCase {
    private final ProviderStatusPort providerStatusPort;
    private final TokenRevocationPort tokenRevocationPort;
    private final AuthAuditPort authAuditPort;

    public AuthStatusUseCase(
            ProviderStatusPort providerStatusPort,
            TokenRevocationPort tokenRevocationPort,
            AuthAuditPort authAuditPort
    ) {
        this.providerStatusPort = providerStatusPort;
        this.tokenRevocationPort = tokenRevocationPort;
        this.authAuditPort = authAuditPort;
    }

    public AuthProviderStatusSnapshot providerStatus() {
        return providerStatusPort.snapshot();
    }

    public int revokedTokenCount() {
        return tokenRevocationPort.activeRevokedCount();
    }

    public List<AuthAuditEntry> recentSecurityEvents(int limit) {
        return authAuditPort.latest(Math.max(1, Math.min(limit, 100)));
    }
}
