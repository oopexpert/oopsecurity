package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AuditEvent;

/** A synchronous listener for a published security audit event. */
@FunctionalInterface
public interface AuditEventListener {

    void onAuditEvent(AuditEvent event);
}
