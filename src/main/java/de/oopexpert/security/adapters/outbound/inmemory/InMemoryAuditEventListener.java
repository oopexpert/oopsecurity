package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.application.AuditEventListener;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.Objects;

/** Persists audit events in memory using the same commit/rollback boundary as business data. */
public final class InMemoryAuditEventListener implements AuditEventListener {

    private final UnitOfWorkPort unitOfWork;

    public InMemoryAuditEventListener(UnitOfWorkPort unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork must not be null");
    }

    @Override
    public void onAuditEvent(AuditEvent event) {
        if (unitOfWork.isActive()
                && event.outcome() != AuditEvent.Outcome.DENIED
                && event.outcome() != AuditEvent.Outcome.FAILURE) {
            unitOfWork.publishAudit(event);
        } else {
            unitOfWork.publishAuditIndependently(event);
        }
    }
}
