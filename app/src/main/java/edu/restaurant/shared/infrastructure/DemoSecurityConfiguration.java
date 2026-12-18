package edu.restaurant.shared.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.auth.application.FederatedAuthenticationUseCase;
import edu.restaurant.features.auth.infrastructure.security.FederatedBearerAuthenticationFilter;
import edu.restaurant.features.auth.infrastructure.security.FederatedSessionAuthenticationFilter;
import edu.restaurant.features.auth.infrastructure.security.SecurityErrorResponseWriter;
import edu.restaurant.shared.presentation.ApiError;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.MDC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
@EnableWebSecurity
public class DemoSecurityConfiguration {
    private static final Logger logger = LoggerFactory.getLogger(DemoSecurityConfiguration.class);
    @Bean
    SecurityFilterChain apiSecurity(
            HttpSecurity http,
            AuthenticationEntryPoint entryPoint,
            AccessDeniedHandler deniedHandler,
            ObjectProvider<FederatedAuthenticationUseCase> federatedAuthProvider,
            ObjectProvider<SecurityErrorResponseWriter> securityErrorWriterProvider
    ) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/demo/laboratory/runs/**", "/api/demo/laboratory/durability/**")
                        .hasAnyRole("LAB_OPERATOR", "ADMIN")
                        .requestMatchers("/api/demo/laboratory/**")
                        .hasAnyRole("LAB_VIEWER", "LAB_OPERATOR", "VIEWER", "ADMIN")
                        .anyRequest().permitAll())
                .httpBasic(basic -> basic.authenticationEntryPoint(entryPoint))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint).accessDeniedHandler(deniedHandler))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .ignoringRequestMatchers(request -> !request.getRequestURI().startsWith("/api/demo/laboratory/")));

        FederatedAuthenticationUseCase federatedAuth = federatedAuthProvider.getIfAvailable();
        SecurityErrorResponseWriter errorWriter = securityErrorWriterProvider.getIfAvailable();
        if (federatedAuth != null && errorWriter != null) {
            http.addFilterBefore(
                    new FederatedBearerAuthenticationFilter(federatedAuth, errorWriter),
                    UsernamePasswordAuthenticationFilter.class
            );
            http.addFilterAfter(
                    new FederatedSessionAuthenticationFilter(),
                    FederatedBearerAuthenticationFilter.class
            );
        }

        return http.build();
    }

    @Bean
    PasswordEncoder labPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService labUsers(PasswordEncoder encoder,
                                @Value("${security.lab.reader.username:lab-reader}") String readerUsername,
                                @Value("${security.lab.reader.password:}") String readerPassword,
                                @Value("${security.lab.operator.username:lab-operator}") String operatorUsername,
                                @Value("${security.lab.operator.password:}") String operatorPassword) {
        List<UserDetails> users = new ArrayList<>();
        if (!readerPassword.isBlank()) {
            users.add(User.withUsername(readerUsername).password(encoder.encode(readerPassword)).roles("LAB_VIEWER").build());
        }
        if (!operatorPassword.isBlank()) {
            users.add(User.withUsername(operatorUsername).password(encoder.encode(operatorPassword))
                    .roles("LAB_VIEWER", "LAB_OPERATOR").build());
        }
        return new InMemoryUserDetailsManager(users.toArray(UserDetails[]::new));
    }

    @Bean
    AuthenticationEntryPoint apiAuthenticationEntryPoint(ObjectMapper mapper) {
        return (request, response, exception) -> {
            logger.warn("Rejected unauthenticated request method={} path={} requestId={}", request.getMethod(),
                    request.getRequestURI(), MDC.get(CorrelationIdFilter.MDC_KEY));
            boolean isFetch = "fetch".equalsIgnoreCase(request.getHeader("X-Requested-With"));
            writeError(mapper, response, HttpStatus.UNAUTHORIZED,
                    "AUTHENTICATION_REQUIRED", "Se requieren credenciales válidas para esta operación.", !isFetch);
        };
    }

    @Bean
    AccessDeniedHandler apiAccessDeniedHandler(ObjectMapper mapper) {
        return (request, response, exception) -> {
            logger.warn("Authorization denied method={} path={} requestId={}", request.getMethod(),
                    request.getRequestURI(), MDC.get(CorrelationIdFilter.MDC_KEY));
            writeError(mapper, response, HttpStatus.FORBIDDEN,
                    "INSUFFICIENT_PERMISSIONS", "No tienes permisos para realizar esta operación.", false);
        };
    }

    private static void writeError(ObjectMapper mapper, jakarta.servlet.http.HttpServletResponse response,
                                   HttpStatus status, String code, String message,
                                   boolean sendBasicChallenge) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        if (status == HttpStatus.UNAUTHORIZED && sendBasicChallenge) {
            response.setHeader("WWW-Authenticate", "Basic realm=\"Restaurant DBMS laboratory\", charset=\"UTF-8\"");
        }
        mapper.writeValue(response.getOutputStream(), new ApiError(Instant.now(), status.value(), code, message,
                MDC.get(CorrelationIdFilter.MDC_KEY)));
    }
}
