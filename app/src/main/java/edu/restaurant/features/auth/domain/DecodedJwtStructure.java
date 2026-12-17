package edu.restaurant.features.auth.domain;

import java.util.Map;

public record DecodedJwtStructure(
        Map<String, Object> header,
        Map<String, Object> payload,
        String signature,
        String headerBase64Url,
        String payloadBase64Url,
        String signatureBase64Url
) {
}
