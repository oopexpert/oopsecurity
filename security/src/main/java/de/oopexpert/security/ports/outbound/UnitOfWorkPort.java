package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.AuditEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Fuehrt eine zusammengehoerige Menge von Repository-Aenderungen atomar aus.
 * Bei einer RuntimeException oder einem Error muss der persistierte Zustand unveraendert bleiben.
 * Verschachtelte Aufrufe teilen die aussen liegende Transaktion. Schlaegt ein verschachtelter
 * Aufruf fehl, bleibt diese Transaktion rollback-only, auch wenn der Aufrufer den Fehler faengt.
 * Der aussen liegende Aufruf muss dann mit einer RuntimeException fehlschlagen statt zu committen.
 * Aufrufer muessen den Arbeitsablauf innerhalb der Supplier-/Runnable-Grenze halten; Schreibvorgaenge
 * vor/nach diesem Aufruf sind nicht Teil der Transaktion. Externe Seiteneffekte wie Audit oder Session
 * sind ebenfalls nicht automatisch transaktional.
 */
public interface UnitOfWorkPort {

    <T> T execute(Supplier<T> work);

    boolean isActive();

    /**
     * Registers an event to be written in the active transaction. Implementations must reject calls
     * outside a transaction. The event is committed or rolled back with the business changes.
     */
    void publishAudit(AuditEvent event);

    /** Persists an audit event in its own transaction for activity without a business transaction. */
    void publishAuditIndependently(AuditEvent event);

    default void execute(Runnable work) {
        Objects.requireNonNull(work, "work must not be null");
        execute(() -> {
            work.run();
            return null;
        });
    }
}
