package edu.restaurant.features.auth.application;

public record AuthProviderStatusSnapshot(
        boolean localJwtConfigured,
        boolean googleConfigured,
        boolean githubConfigured,
        boolean auth0Configured,
        String auth0Domain,
        String auth0Audience,
        String auth0JwksUri,
        String localJwtIssuer,
        String localJwtAudience
) {
}
