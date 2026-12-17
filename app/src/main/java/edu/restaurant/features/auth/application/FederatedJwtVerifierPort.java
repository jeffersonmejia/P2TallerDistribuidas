package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;

public interface FederatedJwtVerifierPort {
    boolean isConfigured();

    boolean supportsToken(String algorithm, String issuer);

    AuthenticatedPrincipal verify(String rawToken);
}
