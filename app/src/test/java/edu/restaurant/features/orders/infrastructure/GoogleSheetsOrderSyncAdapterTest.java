package edu.restaurant.features.orders.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.restaurant.features.orders.application.OrderCompletedEvent;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class GoogleSheetsOrderSyncAdapterTest {
    private static final OrderCompletedEvent EVENT = new OrderCompletedEvent(12, 4, new BigDecimal("21.50"),
            Instant.parse("2026-11-29T10:00:00Z"), "sheets-request-12");

    @Test
    void sendsOnlyCommittedOrderFieldsAndRequiresAnAcknowledgement() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        try (StubScript script = new StubScript(requestBody, "{\"ok\":true,\"action\":\"inserted\"}")) {
            new GoogleSheetsOrderSyncAdapter(RestClient.builder(), script.url(), "local-test-token", 1000).sync(EVENT);

            assertThat(requestBody.get()).contains("\"eventType\":\"ORDER_COMPLETED\"", "\"orderId\":12",
                    "\"paymentId\":4", "\"amount\":\"21.50\"", "\"requestId\":\"sheets-request-12\"",
                    "\"token\":\"local-test-token\"");
            assertThat(requestBody.get()).doesNotContain("customer", "password", "credential");
        }
    }

    @Test
    void rejectsUnacknowledgedAppsScriptResponses() throws Exception {
        try (StubScript script = new StubScript(new AtomicReference<>(), "{\"ok\":false,\"code\":\"SYNC_FAILED\"}")) {
            var adapter = new GoogleSheetsOrderSyncAdapter(RestClient.builder(), script.url(), "local-test-token", 1000);

            assertThatThrownBy(() -> adapter.sync(EVENT))
                    .isInstanceOf(GoogleSheetsOrderSyncAdapter.GoogleSheetsSyncException.class)
                    .hasMessageContaining("Google Sheets sync failed");
        }
    }

    @Test
    void followsAppsScriptRedirectToReadTheJsonAcknowledgement() throws Exception {
        AtomicReference<String> redirectedMethod = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/exec", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().set("Location", "/result");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/result", exchange -> {
            redirectedMethod.set(exchange.getRequestMethod());
            byte[] bytes = "{\"ok\":true,\"action\":\"inserted\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/exec";
            new GoogleSheetsOrderSyncAdapter(RestClient.builder(), url, "local-test-token", 1000).sync(EVENT);

            assertThat(redirectedMethod.get()).isEqualTo("GET");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void remainsDisabledUntilEndpointAndTokenAreConfigured() {
        new GoogleSheetsOrderSyncAdapter(RestClient.builder(), "", "", 1000).sync(EVENT);
    }

    private static final class StubScript implements AutoCloseable {
        private final HttpServer server;

        private StubScript(AtomicReference<String> requestBody, String responseBody) throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/exec", exchange -> {
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
        }

        private String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/exec";
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
