package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.util.Objects;

/** Bridges published audit events to the configured logging sink. */
public final class AuditLogListener implements AuditEventListener {

    private final AuditPort logger;

    public AuditLogListener(AuditPort logger) {
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void onAuditEvent(AuditEvent event) {
        logger.publish(event);
    }
}
