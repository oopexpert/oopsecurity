package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** Small synchronous event publisher with no external runtime dependencies. */
public final class AuditEventPublisher implements AuditPort {

    private final List<AuditEventListener> listeners = new CopyOnWriteArrayList<>();

    public AuditEventPublisher(List<AuditEventListener> listeners) {
        Objects.requireNonNull(listeners, "listeners must not be null").forEach(this::subscribe);
    }

    public void subscribe(AuditEventListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener must not be null"));
    }

    @Override
    public void publish(AuditEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        RuntimeException failure = null;
        for (AuditEventListener listener : listeners) {
            try {
                listener.onAuditEvent(event);
            } catch (RuntimeException listenerFailure) {
                if (failure == null) {
                    failure = new IllegalStateException("Audit event listener failed", listenerFailure);
                } else {
                    failure.addSuppressed(listenerFailure);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
