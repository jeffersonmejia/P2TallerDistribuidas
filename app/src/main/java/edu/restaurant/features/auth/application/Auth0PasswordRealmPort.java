package edu.restaurant.features.auth.application;

public interface Auth0PasswordRealmPort {
    boolean isConfigured();

    Auth0TokenExchangeResult requestPasswordRealmToken(String username, String password, String scope);

    Auth0TokenExchangeResult requestTestRoleToken(String role);

    String buildFederatedLogoutUrl(String returnToUrl);
}
