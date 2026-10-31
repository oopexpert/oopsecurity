package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.AuditEvent;

/**
 * Nimmt Sicherheitsereignisse entgegen. Ereignisse enthalten niemals Passwoerter.
 */
public interface AuditPort {

    void publish(AuditEvent event);
}
