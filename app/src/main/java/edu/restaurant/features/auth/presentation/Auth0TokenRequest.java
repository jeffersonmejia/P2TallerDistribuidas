package edu.restaurant.features.auth.presentation;

public record Auth0TokenRequest(
        String role,
        String username,
        String password
) {
}
