package edu.restaurant.features.demonstrations.infrastructure;

import edu.restaurant.features.demonstrations.application.DemoPersistenceProbePort;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
public class PostgresDemoPersistenceProbeAdapter implements DemoPersistenceProbePort {
    private final JdbcTemplate jdbc;

    public PostgresDemoPersistenceProbeAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void triggerAuditConstraintViolation(String requestId) {
        jdbc.update("""
                INSERT INTO "Audit_Events" ("action", "result", "actor", "occurred_at", "correlation_id")
                VALUES ('INVALID_LAB_ACTION', 'FAILED', 'DEMO_OPERATOR', CURRENT_TIMESTAMP, ?)
                """, requestId);
    }
}
