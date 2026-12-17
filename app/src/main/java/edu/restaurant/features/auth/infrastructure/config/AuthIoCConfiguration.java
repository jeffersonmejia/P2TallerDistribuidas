package edu.restaurant.features.auth.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.Auth0PasswordRealmPort;
import edu.restaurant.features.auth.application.AuthAuditPort;
import edu.restaurant.features.auth.application.AuthStatusUseCase;
import edu.restaurant.features.auth.application.FederatedAuthenticationUseCase;
import edu.restaurant.features.auth.application.FederatedJwtVerifierPort;
import edu.restaurant.features.auth.application.JwtTokenUseCase;
import edu.restaurant.features.auth.application.LocalJwtPort;
import edu.restaurant.features.auth.application.OAuth2ProviderClientPort;
import edu.restaurant.features.auth.application.ProviderStatusPort;
import edu.restaurant.features.auth.application.TokenRevocationPort;
import edu.restaurant.features.auth.infrastructure.jwt.Auth0JwksJwtVerifierAdapter;
import edu.restaurant.features.auth.infrastructure.jwt.HmacLocalJwtAdapter;
import edu.restaurant.features.auth.infrastructure.jwt.InMemoryAuthAuditAdapter;
import edu.restaurant.features.auth.infrastructure.jwt.InMemoryTokenRevocationAdapter;
import edu.restaurant.features.auth.infrastructure.providers.Auth0OAuth2ClientAdapter;
import edu.restaurant.features.auth.infrastructure.providers.ConfiguredProviderStatusAdapter;
import edu.restaurant.features.auth.infrastructure.providers.GitHubOAuth2ClientAdapter;
import edu.restaurant.features.auth.infrastructure.providers.GoogleOAuth2ClientAdapter;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Dedicated IoC composition root for the federated authentication feature.
 * Wires domain/application use cases exclusively through explicit port abstractions,
 * keeping dependency wiring completely separated from Spring Security filter chains.
 */
@Configuration
@EnableConfigurationProperties(FederatedAuthProperties.class)
public class AuthIoCConfiguration {

    @Bean
    Clock authClock() {
        return Clock.systemUTC();
    }

    @Bean
    HttpClient authProviderHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Bean
    TokenRevocationPort tokenRevocationPort(Clock authClock) {
        return new InMemoryTokenRevocationAdapter(authClock);
    }

    @Bean
    AuthAuditPort authAuditPort() {
        return new InMemoryAuthAuditAdapter();
    }

    @Bean
    LocalJwtPort localJwtPort(FederatedAuthProperties properties, ObjectMapper objectMapper, Clock authClock) {
        return new HmacLocalJwtAdapter(properties, objectMapper, authClock);
    }

    @Bean
    FederatedJwtVerifierPort federatedJwtVerifierPort(FederatedAuthProperties properties) {
        return new Auth0JwksJwtVerifierAdapter(properties);
    }

    @Bean
    OAuth2ProviderClientPort googleOAuth2ClientPort(
            FederatedAuthProperties properties,
            HttpClient authProviderHttpClient,
            ObjectMapper objectMapper,
            Clock authClock
    ) {
        return new GoogleOAuth2ClientAdapter(properties, authProviderHttpClient, objectMapper, authClock);
    }

    @Bean
    OAuth2ProviderClientPort githubOAuth2ClientPort(
            FederatedAuthProperties properties,
            HttpClient authProviderHttpClient,
            ObjectMapper objectMapper,
            Clock authClock
    ) {
        return new GitHubOAuth2ClientAdapter(properties, authProviderHttpClient, objectMapper, authClock);
    }

    @Bean
    Auth0OAuth2ClientAdapter auth0OAuth2ClientAdapter(
            FederatedAuthProperties properties,
            HttpClient authProviderHttpClient,
            ObjectMapper objectMapper,
            LocalJwtPort localJwtPort,
            Clock authClock
    ) {
        return new Auth0OAuth2ClientAdapter(properties, authProviderHttpClient, objectMapper, localJwtPort, authClock);
    }

    @Bean
    ProviderStatusPort providerStatusPort(FederatedAuthProperties properties) {
        return new ConfiguredProviderStatusAdapter(properties);
    }

    @Bean
    JwtTokenUseCase jwtTokenUseCase(
            LocalJwtPort localJwtPort,
            TokenRevocationPort tokenRevocationPort,
            AuthAuditPort authAuditPort,
            Clock authClock
    ) {
        return new JwtTokenUseCase(localJwtPort, tokenRevocationPort, authAuditPort, authClock);
    }

    @Bean
    FederatedAuthenticationUseCase federatedAuthenticationUseCase(
            List<OAuth2ProviderClientPort> providerClients,
            LocalJwtPort localJwtPort,
            FederatedJwtVerifierPort federatedJwtVerifierPort,
            TokenRevocationPort tokenRevocationPort,
            Auth0PasswordRealmPort auth0PasswordRealmPort,
            AuthAuditPort authAuditPort,
            Clock authClock
    ) {
        return new FederatedAuthenticationUseCase(
                providerClients,
                localJwtPort,
                federatedJwtVerifierPort,
                tokenRevocationPort,
                auth0PasswordRealmPort,
                authAuditPort,
                authClock
        );
    }

    @Bean
    AuthStatusUseCase authStatusUseCase(
            ProviderStatusPort providerStatusPort,
            TokenRevocationPort tokenRevocationPort,
            AuthAuditPort authAuditPort
    ) {
        return new AuthStatusUseCase(providerStatusPort, tokenRevocationPort, authAuditPort);
    }
}
