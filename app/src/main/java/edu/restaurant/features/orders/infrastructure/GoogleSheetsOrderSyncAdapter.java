package edu.restaurant.features.orders.infrastructure;

import edu.restaurant.features.orders.application.OrderCompletedEvent;
import edu.restaurant.features.orders.application.OrderCompletionSyncPort;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class GoogleSheetsOrderSyncAdapter implements OrderCompletionSyncPort {
    private static final Logger logger = LoggerFactory.getLogger(GoogleSheetsOrderSyncAdapter.class);
    private final RestClient client;
    private final String webAppUrl;
    private final String syncToken;

    public GoogleSheetsOrderSyncAdapter(RestClient.Builder builder,
                                        @Value("${google.sheets.web-app-url:}") String webAppUrl,
                                        @Value("${google.sheets.sync-token:}") String syncToken,
                                        @Value("${google.sheets.timeout-ms:3000}") int timeoutMillis) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMillis))
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(timeoutMillis));
        this.client = builder.requestFactory(factory).build();
        this.webAppUrl = webAppUrl.trim();
        this.syncToken = syncToken;
    }

    @Override
    public void sync(OrderCompletedEvent event) {
        if (webAppUrl.isBlank() || syncToken.isBlank()) {
            logger.debug("Google Sheets sync is disabled; no endpoint or token configured.");
            return;
        }
        try {
            SyncResponse response = client.post().uri(webAppUrl).contentType(MediaType.APPLICATION_JSON)
                    .body(new SyncRequest(syncToken, "ORDER_COMPLETED", event.orderId(), event.paymentId(),
                            event.amount().toPlainString(), event.occurredAt().toString(), event.correlationId()))
                    .retrieve().body(SyncResponse.class);
            if (response == null || !response.ok()) {
                logger.warn("Google Apps Script rejected order sync orderId={} responseCode={} action={}",
                        event.orderId(), response == null ? "EMPTY_RESPONSE" : response.code(),
                        response == null ? null : response.action());
                throw new IllegalStateException("Google Apps Script did not confirm the order sync.");
            }
        } catch (RestClientException | IllegalStateException exception) {
            throw new GoogleSheetsSyncException(event.orderId(), exception);
        }
    }

    private record SyncRequest(String token, String eventType, int orderId, int paymentId,
                               String amount, String occurredAt, String requestId) { }

    private record SyncResponse(boolean ok, String action, String code) { }

    public static final class GoogleSheetsSyncException extends RuntimeException {
        private GoogleSheetsSyncException(int orderId, Throwable cause) {
            super("Google Sheets sync failed for completed order " + orderId + ".", cause);
        }
    }
}
