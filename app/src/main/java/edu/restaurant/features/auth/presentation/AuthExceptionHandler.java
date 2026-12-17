package edu.restaurant.features.auth.presentation;

import edu.restaurant.features.auth.domain.AuthException;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.presentation.ApiError;
import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {AuthController.class, SecureApiController.class})
public class AuthExceptionHandler {
    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiError> handleAuthException(AuthException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.httpStatus());
        ApiError body = new ApiError(
                Instant.now(),
                status.value(),
                exception.code().name(),
                exception.getMessage(),
                MDC.get(CorrelationIdFilter.MDC_KEY)
        );
        return ResponseEntity.status(status).body(body);
    }
}
