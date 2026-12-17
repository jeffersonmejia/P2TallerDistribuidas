package edu.restaurant.features.auth.infrastructure.security;

import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class FederatedSessionAuthenticationFilter extends OncePerRequestFilter {
    public static final String SESSION_PRINCIPAL_KEY = "FEDERATED_AUTH_PRINCIPAL";
    public static final String SESSION_AUTH0_ACCESS_TOKEN_KEY = "FEDERATED_AUTH0_ACCESS_TOKEN";
    public static final String SESSION_OAUTH_STATE_PREFIX = "FEDERATED_OAUTH_STATE_";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                Object stored = session.getAttribute(SESSION_PRINCIPAL_KEY);
                if (stored instanceof AuthenticatedPrincipal principal) {
                    SecurityContextHolder.getContext().setAuthentication(
                            new FederatedAuthenticationToken(principal, null)
                    );
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
