package edu.restaurant.features.auth.infrastructure.jwt;

import edu.restaurant.features.auth.application.AuthAuditEntry;
import edu.restaurant.features.auth.application.AuthAuditPort;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class InMemoryAuthAuditAdapter implements AuthAuditPort {
    private static final Logger logger = LoggerFactory.getLogger(InMemoryAuthAuditAdapter.class);
    private static final int MAX_ENTRIES = 200;

    private final Deque<AuthAuditEntry> entries = new ConcurrentLinkedDeque<>();

    @Override
    public void record(AuthAuditEntry entry) {
        if (entry == null) {
            return;
        }
        entries.addFirst(entry);
        while (entries.size() > MAX_ENTRIES) {
            entries.pollLast();
        }
        logger.info("Security audit event action={} actor={} provider={} resource={}",
                entry.action(), entry.actor(), entry.provider(), entry.resource());
    }

    @Override
    public List<AuthAuditEntry> latest(int limit) {
        List<AuthAuditEntry> result = new ArrayList<>();
        int count = 0;
        for (AuthAuditEntry entry : entries) {
            if (count >= limit) {
                break;
            }
            result.add(entry);
            count++;
        }
        return result;
    }
}
