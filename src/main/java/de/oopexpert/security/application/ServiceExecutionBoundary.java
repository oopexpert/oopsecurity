package de.oopexpert.security.application;

import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

/** Shared lock and write-transaction boundary for all application handlers. */
final class ServiceExecutionBoundary {

    private final UnitOfWorkPort unitOfWork;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    ServiceExecutionBoundary(UnitOfWorkPort unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork);
    }

    <T> T read(Supplier<T> action) {
        lock.readLock().lock();
        try {
            return action.get();
        } finally {
            lock.readLock().unlock();
        }
    }

    <T> T write(Supplier<T> action) {
        lock.writeLock().lock();
        try {
            return unitOfWork.execute(action);
        } finally {
            lock.writeLock().unlock();
        }
    }

    void writeAction(Runnable action) {
        write(() -> {
            action.run();
            return null;
        });
    }
}
