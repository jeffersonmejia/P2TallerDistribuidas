package edu.restaurant.features.auth.presentation;

import edu.restaurant.features.audit.application.AuditReadPort;
import edu.restaurant.features.auth.application.AuthAuditEntry;
import edu.restaurant.features.auth.application.AuthAuditPort;
import edu.restaurant.features.auth.application.AuthStatusUseCase;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.orders.application.OrderApplicationService;
import edu.restaurant.features.orders.application.OrderPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/secure")
public class SecureApiController {
    private final OrderApplicationService orderApplicationService;
    private final AuditReadPort auditReadPort;
    private final AuthStatusUseCase authStatusUseCase;
    private final AuthAuditPort authAuditPort;
    private final Clock authClock;

    public SecureApiController(
            OrderApplicationService orderApplicationService,
            AuditReadPort auditReadPort,
            AuthStatusUseCase authStatusUseCase,
            AuthAuditPort authAuditPort,
            Clock authClock
    ) {
        this.orderApplicationService = orderApplicationService;
        this.auditReadPort = auditReadPort;
        this.authStatusUseCase = authStatusUseCase;
        this.authAuditPort = authAuditPort;
        this.authClock = authClock;
    }

    @GetMapping("/profile")
    public Map<String, Object> profile(Authentication authentication) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", true);
        body.put("principal", principal);
        return body;
    }

    @GetMapping("/orders")
    public Map<String, Object> protectedOrders(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
            @RequestParam(defaultValue = "") String search,
            Authentication authentication
    ) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        OrderPage orders = orderApplicationService.list(search, page, size);
        return buildOrdersPayload(principal, orders, "read:orders");
    }

    @PostMapping("/orders/checkpoint")
    public Map<String, Object> adminOrdersCheckpoint(Authentication authentication) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        String actor = principal.email() != null ? principal.email() : principal.subject();
        Instant now = Instant.now(authClock);
        authAuditPort.record(new AuthAuditEntry(
                "ADMIN_ORDERS_CHECKPOINT",
                actor,
                principal.provider().id(),
                "/api/secure/orders/checkpoint",
                now,
                Map.of("role", principal.role().code())
        ));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "CHECKPOINT_RECORDED");
        body.put("requiredPermission", "write:orders");
        body.put("actor", actor);
        body.put("provider", principal.provider().id());
        body.put("recordedAt", now);
        return body;
    }

    @GetMapping("/audit-logs")
    public Map<String, Object> protectedAuditLogs(
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int limit,
            Authentication authentication
    ) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        return buildAuditPayload(principal, limit);
    }

    @GetMapping("/auth0/orders")
    public Map<String, Object> auth0Orders(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
            @RequestParam(defaultValue = "") String search,
            Authentication authentication
    ) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        OrderPage orders = orderApplicationService.list(search, page, size);
        return buildOrdersPayload(principal, orders, "read:orders (Auth0 RS256 JWKS)");
    }

    @GetMapping("/auth0/audit-logs")
    public Map<String, Object> auth0AuditLogs(
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int limit,
            Authentication authentication
    ) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        return buildAuditPayload(principal, limit);
    }

    private Map<String, Object> buildOrdersPayload(AuthenticatedPrincipal principal, OrderPage orders, String requiredPermission) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requiredPermission", requiredPermission);
        body.put("authenticatedAs", Map.of(
                "subject", principal.subject(),
                "provider", principal.provider().id(),
                "protocol", principal.protocol(),
                "role", principal.role().code(),
                "permissions", principal.permissions()
        ));
        body.put("ordersCount", orders.totalElements());
        body.put("orders", orders.content());
        return body;
    }

    private Map<String, Object> buildAuditPayload(AuthenticatedPrincipal principal, int limit) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requiredPermission", "read:audit");
        body.put("authenticatedAs", Map.of(
                "subject", principal.subject(),
                "provider", principal.provider().id(),
                "protocol", principal.protocol(),
                "role", principal.role().code(),
                "permissions", principal.permissions()
        ));
        body.put("securityEvents", authStatusUseCase.recentSecurityEvents(limit));
        body.put("paymentAuditEvents", auditReadPort.latest(limit));
        return body;
    }
}
