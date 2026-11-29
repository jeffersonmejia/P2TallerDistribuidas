package edu.restaurant.features.orders.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import edu.restaurant.features.orders.application.OrderApplicationService;
import edu.restaurant.features.orders.application.PaymentOperation;
import edu.restaurant.features.payments.infrastructure.gateway.HttpPaymentGatewayAdapter;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.infrastructure.DemoSecurityConfiguration;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

@WebMvcTest(controllers = OrdersController.class)
@Import({DemoSecurityConfiguration.class, CorrelationIdFilter.class, PaymentDependencyTestConfiguration.class})
class PaymentDependencyHttpIntegrationTest {
    private static final AtomicReference<UpstreamBehavior> BEHAVIOR = new AtomicReference<>(
            new UpstreamBehavior(200, "{\"result\":\"APPROVED\",\"reference\":\"SIM-OK\"}", 0));
    private static HttpServer upstream;
    private static ExecutorService upstreamExecutor;

    @Autowired private MockMvc mvc;
    @MockBean private OrderApplicationService orders;

    @DynamicPropertySource
    static void dependencyProperties(DynamicPropertyRegistry properties) {
        startUpstream();
        properties.add("payment.simulator.base-url", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
        properties.add("payment.simulator.connect-timeout-ms", () -> "500");
        properties.add("payment.simulator.read-timeout-ms", () -> "50");
    }

    @AfterAll
    static void stopUpstream() {
        if (upstream != null) upstream.stop(0);
        if (upstreamExecutor != null) upstreamExecutor.shutdownNow();
    }

    @Test
    void malformedRealUpstreamHttpResponseReturns502() throws Exception {
        BEHAVIOR.set(new UpstreamBehavior(200, "{\"result\":\"UNKNOWN\"}", 0));

        mvc.perform(paymentRequest("invalid-upstream"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("UPSTREAM_INVALID_RESPONSE"));
    }

    @Test
    void upstreamReadTimeoutReturns504() throws Exception {
        BEHAVIOR.set(new UpstreamBehavior(200, "{\"result\":\"APPROVED\",\"reference\":\"SIM-LATE\"}", 300));

        mvc.perform(paymentRequest("timeout-upstream"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("UPSTREAM_TIMEOUT"));
    }

    @Test
    void upstreamUnavailableResponseReturns503() throws Exception {
        BEHAVIOR.set(new UpstreamBehavior(503, "{\"result\":\"UNAVAILABLE\"}", 0));

        mvc.perform(paymentRequest("unavailable-upstream"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder paymentRequest(String key) {
        return post("/api/orders/7/payments").header(CorrelationIdFilter.HEADER, "request-" + key)
                .contentType("application/json")
                .content("{\"paymentMethod\":\"credit\",\"idempotencyKey\":\"" + key + "\"}");
    }

    private static synchronized void startUpstream() {
        if (upstream != null) return;
        try {
            upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            upstreamExecutor = Executors.newCachedThreadPool();
            upstream.setExecutor(upstreamExecutor);
            upstream.createContext("/api/transactions", exchange -> {
                exchange.getRequestBody().readAllBytes();
                UpstreamBehavior behavior = BEHAVIOR.get();
                if (behavior.delayMillis() > 0) {
                    try {
                        Thread.sleep(behavior.delayMillis());
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    }
                }
                byte[] body = behavior.body().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                try {
                    exchange.sendResponseHeaders(behavior.status(), body.length);
                    exchange.getResponseBody().write(body);
                } catch (IOException ignored) {
                    // The client may close the socket after the deliberate timeout.
                } finally {
                    exchange.close();
                }
            });
            upstream.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start the local payment dependency stub.", exception);
        }
    }

    private record UpstreamBehavior(int status, String body, long delayMillis) { }

}

@TestConfiguration
class PaymentDependencyTestConfiguration {
    @Bean
    PaymentOperation paymentOperation(ObjectMapper mapper, Environment environment) {
        CircuitBreaker breaker = CircuitBreaker.of("http-integration-" + System.nanoTime(),
                CircuitBreakerConfig.custom().slidingWindowSize(10).minimumNumberOfCalls(10)
                        .failureRateThreshold(50).waitDurationInOpenState(Duration.ofSeconds(1)).build());
        HttpPaymentGatewayAdapter gateway = new HttpPaymentGatewayAdapter(RestClient.builder(), breaker, mapper,
                environment.getProperty("payment.simulator.base-url", "http://127.0.0.1:8090"), 500, 50);
        return (orderId, paymentMethod, idempotencyKey, injectFailure) -> {
            gateway.authorize(orderId, new BigDecimal("12.50"), idempotencyKey);
            throw new IllegalStateException("The test dependency response unexpectedly authorized.");
        };
    }
}
