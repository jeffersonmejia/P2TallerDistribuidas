package edu.restaurant.features.orders.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientResponseException;

@Component
public class GoogleSheetsObserver {
    private static final Logger logger = LoggerFactory.getLogger(GoogleSheetsObserver.class);
    private final OrderCompletionSyncPort sheetSync;

    public GoogleSheetsObserver(OrderCompletionSyncPort sheetSync) {
        this.sheetSync = sheetSync;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderCompleted(OrderCompletedEvent event) {
        try {
            sheetSync.sync(event);
        } catch (RuntimeException exception) {
            Throwable cause = exception.getCause();
            String failureType = cause == null ? exception.getClass().getSimpleName() : cause.getClass().getSimpleName();
            Integer upstreamStatus = cause instanceof RestClientResponseException responseException
                    ? responseException.getStatusCode().value() : null;
            logger.error("Google Sheets synchronization failed after commit operation=ORDER_COMPLETED orderId={} requestId={} failureType={} upstreamStatus={}",
                    event.orderId(), event.correlationId(), failureType, upstreamStatus);
        }
    }
}
