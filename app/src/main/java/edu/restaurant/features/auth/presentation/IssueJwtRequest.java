package edu.restaurant.features.auth.presentation;

public record IssueJwtRequest(
        String role,
        String email,
        String name,
        Long expiresInSeconds
) {
}
