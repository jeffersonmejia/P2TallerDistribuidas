package edu.restaurant.features.auth.infrastructure.providers;

import edu.restaurant.features.auth.application.AuthProviderStatusSnapshot;
import edu.restaurant.features.auth.application.ProviderStatusPort;
import edu.restaurant.features.auth.infrastructure.config.FederatedAuthProperties;

public class ConfiguredProviderStatusAdapter implements ProviderStatusPort {
    private final FederatedAuthProperties properties;

    public ConfiguredProviderStatusAdapter(FederatedAuthProperties properties) {
        this.properties = properties;
    }

    @Override
    public AuthProviderStatusSnapshot snapshot() {
        FederatedAuthProperties.Auth0Properties auth0 = properties.getAuth0();
        FederatedAuthProperties.JwtProperties jwt = properties.getJwt();
        return new AuthProviderStatusSnapshot(
                jwt.isConfigured(),
                properties.getGoogle().isConfigured(),
                properties.getGithub().isConfigured(),
                auth0.isConfigured(),
                auth0.isJwksConfigured() ? auth0.getDomain() : null,
                auth0.isJwksConfigured() ? auth0.getAudience() : null,
                auth0.isJwksConfigured() ? auth0.resolvedJwksUri() : null,
                jwt.getIssuer(),
                jwt.getAudience()
        );
    }
}
