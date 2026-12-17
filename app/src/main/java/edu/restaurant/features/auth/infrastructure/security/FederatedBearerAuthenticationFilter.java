package edu.restaurant.features.auth.infrastructure.security;

import edu.restaurant.features.auth.application.FederatedAuthenticationUseCase;
import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class FederatedBearerAuthenticationFilter extends OncePerRequestFilter {
    private static final Logger logger = LoggerFactory.getLogger(FederatedBearerAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final FederatedAuthenticationUseCase authenticationUseCase;
    private final SecurityErrorResponseWriter errorWriter;

    public FederatedBearerAuthenticationFilter(
            FederatedAuthenticationUseCase authenticationUseCase,
            SecurityErrorResponseWriter errorWriter
    ) {
        this.authenticationUseCase = authenticationUseCase;
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawToken = header.substring(BEARER_PREFIX.length()).trim();
        if (rawToken.isEmpty()) {
            errorWriter.write(
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "TOKEN_MISSING",
                    "El encabezado Authorization Bearer está vacío.",
                    "Bearer realm=\"Restaurant DBMS\""
            );
            return;
        }

        try {
            boolean auth0OnlyEndpoint = request.getRequestURI().startsWith("/api/secure/auth0/");
            AuthenticatedPrincipal principal = auth0OnlyEndpoint
                    ? authenticationUseCase.verifyAuth0BearerToken(rawToken)
                    : authenticationUseCase.authenticateBearerToken(rawToken);
            SecurityContextHolder.getContext().setAuthentication(new FederatedAuthenticationToken(principal, rawToken));
            filterChain.doFilter(request, response);
        } catch (AuthException ex) {
            SecurityContextHolder.clearContext();
            logger.warn("Bearer authentication rejected path={} code={} status={}",
                    request.getRequestURI(), ex.code(), ex.httpStatus());
            HttpStatus status = HttpStatus.valueOf(ex.httpStatus());
            String authHeader = status == HttpStatus.UNAUTHORIZED
                    ? "Bearer realm=\"Restaurant DBMS\", error=\"" + ex.code().name().toLowerCase() + "\""
                    : null;
            errorWriter.write(response, status, ex.code().name(), ex.getMessage(), authHeader);
        }
    }
}
