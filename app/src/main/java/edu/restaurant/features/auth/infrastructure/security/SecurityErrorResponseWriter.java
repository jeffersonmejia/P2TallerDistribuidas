package edu.restaurant.features.auth.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.presentation.ApiError;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

public class SecurityErrorResponseWriter {
    private final ObjectMapper objectMapper;

    public SecurityErrorResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, HttpStatus status, String code, String message, String authenticateHeader)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        if (authenticateHeader != null && !authenticateHeader.isBlank()) {
            response.setHeader("WWW-Authenticate", authenticateHeader);
        }
        ApiError error = new ApiError(
                Instant.now(),
                status.value(),
                code,
                message,
                MDC.get(CorrelationIdFilter.MDC_KEY)
        );
        objectMapper.writeValue(response.getOutputStream(), error);
    }
}
