package de.oopexpert.security.adapters.outbound.postgres;

import de.oopexpert.security.application.AuditEventListener;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.Objects;

/** Persists business audit events in the active JDBC transaction and standalone events independently. */
public final class PostgresAuditEventListener implements AuditEventListener {

    private final UnitOfWorkPort unitOfWork;

    public PostgresAuditEventListener(UnitOfWorkPort unitOfWork) {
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
