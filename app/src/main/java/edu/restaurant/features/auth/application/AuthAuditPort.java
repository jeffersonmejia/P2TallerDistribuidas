package edu.restaurant.features.auth.application;

import java.util.List;

public interface AuthAuditPort {
    void record(AuthAuditEntry entry);

    List<AuthAuditEntry> latest(int limit);
}
