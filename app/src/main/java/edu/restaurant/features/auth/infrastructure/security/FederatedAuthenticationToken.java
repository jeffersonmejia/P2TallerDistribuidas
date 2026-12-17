package edu.restaurant.features.auth.infrastructure.security;

import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public class FederatedAuthenticationToken extends AbstractAuthenticationToken {
    private final AuthenticatedPrincipal principal;
    private final String credentials;

    public FederatedAuthenticationToken(AuthenticatedPrincipal principal, String credentials) {
        super(toAuthorities(principal));
        this.principal = principal;
        this.credentials = credentials;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return credentials;
    }

    @Override
    public AuthenticatedPrincipal getPrincipal() {
        return principal;
    }

    private static Collection<GrantedAuthority> toAuthorities(AuthenticatedPrincipal principal) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        if (principal.role() != null) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + principal.role().springRoleName()));
        }
        for (String permission : principal.permissions()) {
            authorities.add(new SimpleGrantedAuthority("PERM_" + permission));
        }
        return authorities;
    }
}
