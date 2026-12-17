package edu.restaurant.features.auth.application;

import edu.restaurant.features.auth.domain.DecodedJwtStructure;

public record Auth0TokenExchangeResult(
        String tokenType,
        long expiresIn,
        String scope,
        String accessToken,
        String idToken,
        DecodedJwtStructure decodedAccessToken,
        DecodedJwtStructure decodedIdToken
) {
}
