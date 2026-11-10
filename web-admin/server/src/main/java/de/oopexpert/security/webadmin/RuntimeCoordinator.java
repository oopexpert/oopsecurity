package de.oopexpert.security.webadmin;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.outbound.SessionTokenPort;

import java.io.Console;
import java.io.PrintWriter;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class RuntimeCoordinator {
    private final ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock(true);
    private volatile boolean pending;
    private SecurityAssembly assembly;
    private final Supplier<SecurityAssembly> runtimeFactory;
    private AuditEventStore auditStore;
    private final Supplier<RuntimeGeneration> generationFactory;
    private final Consumer<String> initialPasswordOutput;
    private final BooleanSupplier consoleAvailable;

    RuntimeCoordinator(SecurityAssembly assembly, Supplier<SecurityAssembly> runtimeFactory) {
        this(assembly, runtimeFactory, RuntimeCoordinator::writeInitialPassword,
                () -> System.console() != null);
    }

    RuntimeCoordinator(
            SecurityAssembly assembly,
            Supplier<SecurityAssembly> runtimeFactory,
            Consumer<String> initialPasswordOutput) {
        this(assembly, runtimeFactory, initialPasswordOutput, () -> true);
    }

    RuntimeCoordinator(
            SecurityAssembly assembly,
            Supplier<SecurityAssembly> runtimeFactory,
            Consumer<String> initialPasswordOutput,
            BooleanSupplier consoleAvailable) {
        this.assembly = assembly;
        this.runtimeFactory = runtimeFactory;
        this.auditStore = new AuditEventStore();
        this.generationFactory = () -> new RuntimeGeneration(this.runtimeFactory.get(), new AuditEventStore());
        this.initialPasswordOutput = initialPasswordOutput;
        this.consoleAvailable = consoleAvailable;
    }

    RuntimeCoordinator(RuntimeGeneration generation, Supplier<RuntimeGeneration> generationFactory) {
        this(generation, generationFactory, RuntimeCoordinator::writeInitialPassword, () -> System.console() != null);
    }

    RuntimeCoordinator(
            RuntimeGeneration generation,
            Supplier<RuntimeGeneration> generationFactory,
            Consumer<String> initialPasswordOutput,
            BooleanSupplier consoleAvailable) {
        this.assembly = generation.assembly();
        this.auditStore = generation.auditStore();
        this.generationFactory = generationFactory;
        this.runtimeFactory = () -> this.generationFactory.get().assembly();
        this.initialPasswordOutput = initialPasswordOutput;
        this.consoleAvailable = consoleAvailable;
    }

    Lease acquire() {
        if (pending) throw new WebException(503, "RESET_PENDING", "Der Zustand wird neu gestartet.");
        lifecycle.readLock().lock();
        if (pending) { lifecycle.readLock().unlock(); throw new WebException(503, "RESET_PENDING", "Der Zustand wird neu gestartet."); }
        return new Lease(assembly, auditStore, lifecycle);
    }

    Lease acquireForReset() {
        if (pending) throw resetAlreadyPending();
        lifecycle.readLock().lock();
        if (pending) {
            lifecycle.readLock().unlock();
            throw resetAlreadyPending();
        }
        return new Lease(assembly, auditStore, lifecycle);
    }

    void ensureResetNotPending() {
        if (pending) throw resetAlreadyPending();
    }

    synchronized void markResetPending() {
        if (lifecycle.getReadHoldCount() == 0) throw new IllegalStateException();
        ensureResetNotPending();
        pending = true;
    }

    String resetReserved() {
        return resetReserved(() -> { });
    }

    String resetReserved(Runnable beforePublish) {
        lifecycle.writeLock().lock();
        try {
            SecurityAssembly fresh;
            AuditEventStore freshAuditStore;
            String password;
            try {
                RuntimeGeneration generation = generationFactory.get();
                fresh = generation.assembly();
                freshAuditStore = generation.auditStore();
                if (!consoleAvailable.getAsBoolean()) throw new IllegalStateException("Console unavailable");
                password = fresh.initialAdminPassword().orElseThrow();
            } catch (RuntimeException exception) {
                pending = false;
                throw new WebException(503, "RESET_FAILED", "Der Neustart konnte nicht abgeschlossen werden.");
            }
            try {
                initialPasswordOutput.accept(password);
            } catch (RuntimeException exception) {
                pending = false;
                throw new WebException(503, "RESET_CREDENTIAL_OUTPUT_FAILED",
                        "Der Neustart wurde abgebrochen; der bisherige Zustand bleibt aktiv, aber die Passwortausgabe ist fehlgeschlagen.");
            }
            beforePublish.run();
            assembly = fresh;
            auditStore = freshAuditStore;
            pending = false;
            return "COMPLETED";
        } finally {
            lifecycle.writeLock().unlock();
        }
    }

    private WebException resetAlreadyPending() {
        return new WebException(409, "RESET_ALREADY_PENDING", "Der Neustart laeuft bereits.");
    }

    private static void writeInitialPassword(String password) {
        Console console = System.console();
        if (console == null) throw new IllegalStateException("Console unavailable");
        PrintWriter writer = console.writer();
        writer.printf("Web-Admin Initialzugang: Benutzername security_admin, Passwort %s%n", password);
        writer.flush();
        if (writer.checkError()) throw new IllegalStateException("Console output failed");
    }

    record RuntimeGeneration(SecurityAssembly assembly, AuditEventStore auditStore) { }

    static final class Lease implements AutoCloseable {
        final SecurityAssembly assembly;
        final SecurityUseCase useCase;
        final SessionTokenPort tokens;
        final AuditQueryService auditQueryService;
        private final ReentrantReadWriteLock lifecycle;
        private Lease(SecurityAssembly assembly, AuditEventStore auditStore, ReentrantReadWriteLock lifecycle) {
            this.assembly = assembly;
            this.auditQueryService = new AuditQueryService(auditStore);
            this.useCase = assembly.useCase();
            this.tokens = assembly.sessionTokens().orElseThrow();
            this.lifecycle = lifecycle;
        }
        @Override public void close() { lifecycle.readLock().unlock(); }
    }
}
