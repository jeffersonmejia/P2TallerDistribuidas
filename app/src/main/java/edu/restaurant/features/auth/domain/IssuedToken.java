package edu.restaurant.features.auth.domain;

import java.time.Instant;

public record IssuedToken(
        String accessToken,
        String tokenType,
        String tokenId,
        Instant expiresAt,
        DecodedJwtStructure decoded
) {
}
