package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.domain.DecodedJwtStructure;
import edu.restaurant.features.auth.domain.IssuedToken;

public interface LocalJwtPort {
    boolean isConfigured();

    IssuedToken issue(IssueLocalTokenCommand command);

    DecodedJwtStructure decodeStructure(String rawToken);

    AuthenticatedPrincipal verify(String rawToken);
}
