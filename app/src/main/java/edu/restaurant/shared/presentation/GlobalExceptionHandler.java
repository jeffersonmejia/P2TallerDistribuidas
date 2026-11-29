package edu.restaurant.shared.presentation;

import edu.restaurant.features.orders.domain.OrderException;
import edu.restaurant.features.payments.application.PaymentDependencyException;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.orm.jpa.JpaSystemException;
import org.hibernate.exception.JDBCConnectionException;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.NoHandlerFoundException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoHandlerFoundException exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "NOT_FOUND", "No se encontró el recurso solicitado.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleMissingResource(NoResourceFoundException exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "NOT_FOUND", "No se encontró el recurso solicitado.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleResponseStatus(ResponseStatusException exception, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        if (status == HttpStatus.FORBIDDEN) {
            logger.warn("Forbidden request method={} path={} requestId={}", request.getMethod(), request.getRequestURI(),
                    org.slf4j.MDC.get(CorrelationIdFilter.MDC_KEY));
            return response(status, "FORBIDDEN", "El acceso a este recurso está restringido.");
        }
        if (status == HttpStatus.NOT_FOUND) {
            return response(status, "NOT_FOUND", "No se encontró el recurso solicitado.");
        }
        return response(status, "REQUEST_REJECTED", "La solicitud no pudo procesarse.");
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleInvalidRequest(Exception exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "La solicitud no tiene un formato válido.");
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Uno o más parámetros de la solicitud no son válidos.");
    }

    @ExceptionHandler(PaymentDependencyException.class)
    public ResponseEntity<ApiError> handlePaymentDependency(PaymentDependencyException exception, HttpServletRequest request) {
        HttpStatus status = switch (exception.reason()) {
            case INVALID_RESPONSE -> HttpStatus.BAD_GATEWAY;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;
        };
        String code = switch (exception.reason()) {
            case INVALID_RESPONSE -> "UPSTREAM_INVALID_RESPONSE";
            case UNAVAILABLE -> "UPSTREAM_UNAVAILABLE";
            case TIMEOUT -> "UPSTREAM_TIMEOUT";
        };
        logger.warn("Dependencia de pagos falló operation=authorize status={} requestId={}", status.value(),
                org.slf4j.MDC.get(CorrelationIdFilter.MDC_KEY), exception);
        String message = switch (exception.reason()) {
            case INVALID_RESPONSE -> "El servicio externo devolvió una respuesta no válida.";
            case UNAVAILABLE -> "El servicio externo no está disponible temporalmente.";
            case TIMEOUT -> "El servicio externo excedió el tiempo de espera.";
        };
        return response(status, code, message);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handlePersistenceConflict(DataIntegrityViolationException exception, HttpServletRequest request) {
        logger.warn("Restricción de persistencia rechazada method={} path={} requestId={} exceptionType={}",
                request.getMethod(), request.getRequestURI(), org.slf4j.MDC.get(CorrelationIdFilter.MDC_KEY),
                exception.getClass().getSimpleName());
        return response(HttpStatus.CONFLICT, "PERSISTENCE_CONFLICT", "La operación entra en conflicto con los datos actuales.");
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    public ResponseEntity<ApiError> handleDatabaseUnavailable(Exception exception, HttpServletRequest request) {
        logger.error("Base de datos no disponible operation={} {} requestId={}", request.getMethod(), request.getRequestURI(),
                org.slf4j.MDC.get(CorrelationIdFilter.MDC_KEY), exception);
        return response(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_UNAVAILABLE", "La base de datos no está disponible temporalmente.");
    }

    @ExceptionHandler(JpaSystemException.class)
    public ResponseEntity<ApiError> handleJpaSystemFailure(JpaSystemException exception, HttpServletRequest request) {
        if (isDatabaseConnectionFailure(exception)) return handleDatabaseUnavailable(exception, request);
        return handleUnexpected(exception, request);
    }

    @ExceptionHandler(OrderException.class)
    public ResponseEntity<ApiError> handleOrderException(OrderException exception) {
        HttpStatus status = switch (exception.reason()) {
            case VALIDATION -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case STATE_CONFLICT, PAYMENT_ALREADY_CONFIRMED -> HttpStatus.CONFLICT;
            case PAYMENT_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        String code = switch (exception.reason()) {
            case VALIDATION -> "VALIDATION_ERROR";
            case NOT_FOUND -> "NOT_FOUND";
            case STATE_CONFLICT -> "ORDER_STATE_CONFLICT";
            case PAYMENT_ALREADY_CONFIRMED -> "PAYMENT_ALREADY_CONFIRMED";
            case PAYMENT_UNAVAILABLE -> "PAYMENT_PROVIDER_UNAVAILABLE";
        };
        return response(status, code, exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception exception, HttpServletRequest request) {
        logger.error("Error no controlado en {} {}", request.getMethod(), request.getRequestURI(), exception);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Ocurrió un error interno.");
    }

    private ResponseEntity<ApiError> response(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ApiError(
                Instant.now(), status.value(), code, message, MDC.get(CorrelationIdFilter.MDC_KEY)));
    }

    private static boolean isDatabaseConnectionFailure(Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof JDBCConnectionException) return true;
            if (current instanceof SQLException sqlException) {
                String state = sqlException.getSQLState();
                if (state != null && (state.startsWith("08") || state.equals("57P01") || state.equals("57P02") || state.equals("57P03"))) {
                    return true;
                }
            }
        }
        return false;
    }
}

