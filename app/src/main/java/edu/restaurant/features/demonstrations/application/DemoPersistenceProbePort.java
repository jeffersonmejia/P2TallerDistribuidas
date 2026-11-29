package edu.restaurant.features.demonstrations.application;

public interface DemoPersistenceProbePort {
    void triggerAuditConstraintViolation(String requestId);
}
