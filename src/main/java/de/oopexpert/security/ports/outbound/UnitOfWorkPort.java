package de.oopexpert.security.ports.outbound;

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

    default void execute(Runnable work) {
        Objects.requireNonNull(work, "work must not be null");
        execute(() -> {
            work.run();
            return null;
        });
    }
}
