package edu.restaurant.features.payments.application;

public final class PaymentDependencyException extends RuntimeException {
    public enum Reason { INVALID_RESPONSE, UNAVAILABLE, TIMEOUT }

    private final Reason reason;

    private PaymentDependencyException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public static PaymentDependencyException invalidResponse(Throwable cause) {
        return new PaymentDependencyException(Reason.INVALID_RESPONSE, "Invalid response from payment dependency.", cause);
    }

    public static PaymentDependencyException unavailable(Throwable cause) {
        return new PaymentDependencyException(Reason.UNAVAILABLE, "Payment dependency is unavailable.", cause);
    }

    public static PaymentDependencyException timeout(Throwable cause) {
        return new PaymentDependencyException(Reason.TIMEOUT, "Payment dependency request timed out.", cause);
    }
}
