package edu.restaurant.features.auth.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.FederatedAuthenticationUseCase;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Dedicated Spring Security configuration for federated authentication (/api/auth/**)
 * and token/RBAC-protected endpoints (/api/secure/**).
 * Kept completely isolated from IoC bean wiring (AuthIoCConfiguration) and from the
 * laboratory Basic-auth chain (DemoSecurityConfiguration).
 */
@Configuration
public class FederatedSecurityConfiguration {
    private static final Logger logger = LoggerFactory.getLogger(FederatedSecurityConfiguration.class);

    @Bean
    SecurityErrorResponseWriter securityErrorResponseWriter(ObjectMapper objectMapper) {
        return new SecurityErrorResponseWriter(objectMapper);
    }

    @Bean
    @Order(1)
    SecurityFilterChain federatedApiSecurityFilterChain(
            HttpSecurity http,
            FederatedAuthenticationUseCase authenticationUseCase,
            SecurityErrorResponseWriter errorWriter
    ) throws Exception {
        FederatedBearerAuthenticationFilter bearerFilter =
                new FederatedBearerAuthenticationFilter(authenticationUseCase, errorWriter);
        FederatedSessionAuthenticationFilter sessionFilter =
                new FederatedSessionAuthenticationFilter();

        AuthenticationEntryPoint federatedEntryPoint = (request, response, ex) -> {
            logger.warn("Federated authentication required method={} path={} requestId={}",
                    request.getMethod(), request.getRequestURI(), MDC.get(CorrelationIdFilter.MDC_KEY));
            errorWriter.write(
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "AUTHENTICATION_REQUIRED",
                    "Se requiere una sesión federada activa o un token Bearer válido.",
                    "Bearer realm=\"Restaurant DBMS\""
            );
        };

        AccessDeniedHandler federatedDeniedHandler = (request, response, ex) -> {
            logger.warn("Federated authorization denied method={} path={} requestId={}",
                    request.getMethod(), request.getRequestURI(), MDC.get(CorrelationIdFilter.MDC_KEY));
            errorWriter.write(
                    response,
                    HttpStatus.FORBIDDEN,
                    "INSUFFICIENT_PERMISSIONS",
                    "No tienes permisos suficientes para acceder a este recurso protegido.",
                    null
            );
        };

        http.securityMatcher("/api/auth/**", "/api/secure/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(federatedEntryPoint)
                        .accessDeniedHandler(federatedDeniedHandler))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/secure/profile").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/secure/orders", "/api/secure/auth0/orders")
                        .hasAuthority("PERM_read:orders")
                        .requestMatchers(HttpMethod.POST, "/api/secure/orders/checkpoint")
                        .hasAuthority("PERM_write:orders")
                        .requestMatchers(HttpMethod.GET, "/api/secure/audit-logs", "/api/secure/auth0/audit-logs")
                        .hasAuthority("PERM_read:audit")
                        .anyRequest().authenticated())
                .addFilterBefore(bearerFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(sessionFilter, FederatedBearerAuthenticationFilter.class);

        return http.build();
    }
}
