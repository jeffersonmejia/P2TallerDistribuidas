package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthProvider;

public interface OAuth2ProviderClientPort {
    AuthProvider provider();

    boolean isConfigured();

    String buildAuthorizationUrl(String state);

    OAuth2CallbackResult exchangeCodeAndFetchProfile(String authorizationCode);
}
