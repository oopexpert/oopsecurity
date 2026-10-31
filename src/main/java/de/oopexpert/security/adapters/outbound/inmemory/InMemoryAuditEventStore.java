package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.application.AuditEventListener;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** In-memory audit event sink used by the in-memory assembly and tests. */
public final class InMemoryAuditEventStore implements AuditPort, AuditEventListener {

    private final List<AuditEvent> events = new ArrayList<>();

    @Override
    public synchronized void publish(AuditEvent event) {
        append(event);
    }

    @Override
    public void onAuditEvent(AuditEvent event) {
        publish(event);
    }

    synchronized void append(AuditEvent event) {
        events.add(Objects.requireNonNull(event, "event must not be null"));
    }

    public synchronized List<AuditEvent> events() {
        return List.copyOf(events);
    }
}
