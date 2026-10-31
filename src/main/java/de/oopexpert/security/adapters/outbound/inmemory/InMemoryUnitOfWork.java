package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Transactional boundary shared by all in-memory repositories and the secured-object registry.
 * Repository calls made outside {@link #execute(Supplier)} are intentionally not transactional.
 */
public final class InMemoryUnitOfWork implements UnitOfWorkPort {

    private final InMemorySecurityDatabase database;
    private final InMemorySecuredObjectRegistry registry;
    private final InMemoryAuditEventStore auditEvents;
    private final ThreadLocal<TransactionContext> current = new ThreadLocal<>();

    public InMemoryUnitOfWork(InMemorySecurityDatabase database, InMemorySecuredObjectRegistry registry) {
        this(database, registry, new InMemoryAuditEventStore());
    }

    public InMemoryUnitOfWork(
            InMemorySecurityDatabase database,
            InMemorySecuredObjectRegistry registry,
            InMemoryAuditEventStore auditEvents) {
        this.database = Objects.requireNonNull(database);
        this.registry = Objects.requireNonNull(registry);
        this.auditEvents = Objects.requireNonNull(auditEvents);
    }

    @Override
    public synchronized <T> T execute(Supplier<T> work) {
        Objects.requireNonNull(work, "work must not be null");
        TransactionContext enclosing = current.get();
        if (enclosing != null) {
            if (enclosing.rollbackOnly) {
                throw rollbackOnlyException(enclosing);
            }
            try {
                return work.get();
            } catch (RuntimeException | Error failure) {
                enclosing.markRollbackOnly(failure);
                throw failure;
            }
        }

        TransactionContext transaction = new TransactionContext(database.snapshot(), registry.snapshot());
        current.set(transaction);
        Throwable transactionFailure = null;
        try {
            T result = work.get();
            if (transaction.rollbackOnly) {
                throw rollbackOnlyException(transaction);
            }
            transaction.auditEvents.forEach(auditEvents::append);
            return result;
        } catch (RuntimeException | Error failure) {
            transactionFailure = failure;
            if (!transaction.rolledBack) {
                rollback(transaction, failure);
            }
            throw failure;
        } finally {
            current.remove();
            for (AuditEvent event : transaction.independentAuditEvents) {
                try {
                    auditEvents.append(event);
                } catch (RuntimeException | Error auditFailure) {
                    if (transactionFailure != null) {
                        transactionFailure.addSuppressed(auditFailure);
                    } else {
                        throw auditFailure;
                    }
                }
            }
        }
    }

    @Override
    public boolean isActive() {
        return current.get() != null;
    }

    @Override
    public void publishAudit(AuditEvent event) {
        TransactionContext transaction = current.get();
        if (transaction == null) {
            throw new IllegalStateException("Transactional audit event requires an active unit of work");
        }
        transaction.auditEvents.add(Objects.requireNonNull(event, "event must not be null"));
    }

    @Override
    public void publishAuditIndependently(AuditEvent event) {
        TransactionContext transaction = current.get();
        if (transaction == null) {
            auditEvents.append(Objects.requireNonNull(event, "event must not be null"));
        } else {
            transaction.independentAuditEvents.add(Objects.requireNonNull(event, "event must not be null"));
        }
    }

    private IllegalStateException rollbackOnlyException(TransactionContext transaction) {
        return new IllegalStateException(
                "Transaction was marked rollback-only by a failed nested operation.",
                transaction.rollbackCause);
    }

    private void rollback(TransactionContext transaction, Throwable failure) {
        try {
            database.restore(transaction.databaseSnapshot);
            registry.restore(transaction.registrySnapshot);
            transaction.rolledBack = true;
        } catch (RuntimeException | Error rollbackFailure) {
            failure.addSuppressed(rollbackFailure);
        }
    }

    private static final class TransactionContext {
        private final InMemorySecurityDatabase.Snapshot databaseSnapshot;
        private final Map<SecuredObjectId, de.oopexpert.security.domain.model.SecuredObject> registrySnapshot;
        private boolean rollbackOnly;
        private boolean rolledBack;
        private Throwable rollbackCause;
        private final java.util.List<AuditEvent> auditEvents = new java.util.ArrayList<>();
        private final java.util.List<AuditEvent> independentAuditEvents = new java.util.ArrayList<>();

        private TransactionContext(
                InMemorySecurityDatabase.Snapshot databaseSnapshot,
                Map<SecuredObjectId, de.oopexpert.security.domain.model.SecuredObject> registrySnapshot) {
            this.databaseSnapshot = databaseSnapshot;
            this.registrySnapshot = registrySnapshot;
        }

        private void markRollbackOnly(Throwable failure) {
            rollbackOnly = true;
            if (rollbackCause == null) {
                rollbackCause = failure;
            } else if (rollbackCause != failure) {
                rollbackCause.addSuppressed(failure);
            }
        }
    }
}
