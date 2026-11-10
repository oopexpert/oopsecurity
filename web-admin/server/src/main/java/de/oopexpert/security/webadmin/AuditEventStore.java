package de.oopexpert.security.webadmin;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Runtime-local, bounded sink for published security events. */
final class AuditEventStore implements AuditPort, AuditReadPort {
    static final int CAPACITY = 10_000;
    private final String generation = UUID.randomUUID().toString();
    private final ArrayDeque<SequencedAuditEvent> events = new ArrayDeque<>();
    private long sequence;

    @Override
    public synchronized void publish(AuditEvent event) {
        SequencedAuditEvent sequenced = new SequencedAuditEvent(++sequence, Objects.requireNonNull(event));
        events.addLast(sequenced);
        if (events.size() > CAPACITY) events.removeFirst();
    }

    @Override
    public synchronized AuditSnapshot snapshot() {
        return new AuditSnapshot(generation, sequence, List.copyOf(events));
    }
}
