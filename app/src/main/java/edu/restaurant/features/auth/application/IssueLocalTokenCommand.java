package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.AuthRole;
import java.util.List;

public record IssueLocalTokenCommand(
        String subject,
        String email,
        String name,
        AuthRole role,
        List<String> permissions,
        Long expiresInSeconds
) {
}
