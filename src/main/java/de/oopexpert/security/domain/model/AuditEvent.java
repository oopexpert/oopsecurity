package de.oopexpert.security.domain.model;

public record AuditEvent(
        long timestamp,
        String principal,
        String action,
        String target,
        Outcome outcome) {

    public enum Outcome {
        ALLOWED,
        DENIED,
        SUCCESS,
        FAILURE
    }

    public AuditEvent {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action must not be blank");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("outcome must not be null");
        }
    }
}
