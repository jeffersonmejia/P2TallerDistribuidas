package edu.restaurant.shared.presentation;

import static org.assertj.core.api.Assertions.assertThat;

import edu.restaurant.features.payments.application.PaymentDependencyException;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void clearCorrelation() {
        MDC.remove(CorrelationIdFilter.MDC_KEY);
    }

    @Test
    void mapsInvalidUpstreamResponsesTo502WithRequestId() {
        MDC.put(CorrelationIdFilter.MDC_KEY, "upstream-502");

        var response = handler.handlePaymentDependency(PaymentDependencyException.invalidResponse(null), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).extracting(ApiError::code).isEqualTo("UPSTREAM_INVALID_RESPONSE");
        assertThat(response.getBody()).extracting(ApiError::requestId).isEqualTo("upstream-502");
    }

    @Test
    void mapsDependencyTimeoutsTo504WithoutLeakingInternalDetails() {
        var response = handler.handlePaymentDependency(
                PaymentDependencyException.timeout(new IllegalStateException("private endpoint detail")), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(response.getBody().code()).isEqualTo("UPSTREAM_TIMEOUT");
        assertThat(response.getBody().message()).doesNotContain("private endpoint detail");
    }

    @Test
    void mapsDatabaseUnavailabilityAndConstraintConflictsToSafeStatuses() {
        HttpServletRequest request = new MockHttpServletRequest("GET", "/api/orders");
        var unavailable = handler.handleDatabaseUnavailable(
                new DataAccessResourceFailureException("private database hostname"), request);
        var conflict = handler.handlePersistenceConflict(
                new DataIntegrityViolationException("private SQL statement"), request);

        assertThat(unavailable.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(unavailable.getBody().code()).isEqualTo("DATABASE_UNAVAILABLE");
        assertThat(unavailable.getBody().message()).doesNotContain("private database hostname");
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().code()).isEqualTo("PERSISTENCE_CONFLICT");
        assertThat(conflict.getBody().message()).doesNotContain("private SQL statement");
    }
}
