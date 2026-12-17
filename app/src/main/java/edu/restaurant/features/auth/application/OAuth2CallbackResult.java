package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;

public record OAuth2CallbackResult(
        AuthenticatedPrincipal principal,
        String providerAccessToken,
        boolean hasIdToken
) {
}
