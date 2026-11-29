package edu.restaurant.shared.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.shared.presentation.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.MDC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ApiRateLimitFilter extends OncePerRequestFilter {
    private static final Logger logger = LoggerFactory.getLogger(ApiRateLimitFilter.class);
    private final ObjectMapper mapper;
    private final int maxRequests;
    private final long windowMillis;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong requestCount = new AtomicLong();

    public ApiRateLimitFilter(ObjectMapper mapper,
                              @Value("${api.rate-limit.max-requests:60}") int maxRequests,
                              @Value("${api.rate-limit.window-seconds:60}") long windowSeconds) {
        this.mapper = mapper;
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMillis = Math.max(1, windowSeconds) * 1000;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || request.getRequestURI().equals("/api/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis();
        AtomicBoolean allowed = new AtomicBoolean();
        windows.compute(request.getRemoteAddr(), (key, current) -> {
            if (current == null || now - current.startedAtMillis() >= windowMillis) {
                allowed.set(true);
                return new Window(now, 1);
            }
            if (current.requestCount() < maxRequests) {
                allowed.set(true);
                return new Window(current.startedAtMillis(), current.requestCount() + 1);
            }
            return current;
        });
        if (!allowed.get()) {
            logger.warn("Rate limit exceeded method={} path={} remoteAddress={} requestId={}", request.getMethod(),
                    request.getRequestURI(), request.getRemoteAddr(), MDC.get(CorrelationIdFilter.MDC_KEY));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            mapper.writeValue(response.getOutputStream(), new ApiError(Instant.now(), HttpStatus.TOO_MANY_REQUESTS.value(),
                    "RATE_LIMIT_EXCEEDED", "Se superó el límite de solicitudes. Inténtalo nuevamente más tarde.",
                    MDC.get(CorrelationIdFilter.MDC_KEY)));
            return;
        }
        if (requestCount.incrementAndGet() % 256 == 0) {
            windows.entrySet().removeIf(entry -> now - entry.getValue().startedAtMillis() >= windowMillis);
        }
        chain.doFilter(request, response);
    }

    private record Window(long startedAtMillis, int requestCount) { }
}
