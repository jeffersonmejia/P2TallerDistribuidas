package edu.restaurant.features.auth.domain;

public class AuthException extends RuntimeException {
    private final AuthErrorCode code;
    private final int httpStatus;

    private AuthException(AuthErrorCode code, int httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public AuthErrorCode code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public static AuthException badRequest(AuthErrorCode code, String message) {
        return new AuthException(code, 400, message, null);
    }

    public static AuthException unauthorized(AuthErrorCode code, String message) {
        return new AuthException(code, 401, message, null);
    }

    public static AuthException unauthorized(AuthErrorCode code, String message, Throwable cause) {
        return new AuthException(code, 401, message, cause);
    }

    public static AuthException forbidden(String message) {
        return new AuthException(AuthErrorCode.INSUFFICIENT_PERMISSIONS, 403, message, null);
    }

    public static AuthException serviceUnavailable(AuthErrorCode code, String message) {
        return new AuthException(code, 503, message, null);
    }

    public static AuthException upstreamFailure(AuthErrorCode code, String message, Throwable cause) {
        return new AuthException(code, 502, message, cause);
    }
}
