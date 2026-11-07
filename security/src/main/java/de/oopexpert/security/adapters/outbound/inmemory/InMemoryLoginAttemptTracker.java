package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.LoginAttemptTrackerPort;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** In-memory login throttling state, scoped to one assembly. */
public final class InMemoryLoginAttemptTracker implements LoginAttemptTrackerPort {

    private final Map<UserId, Attempts> attemptsByUser = new HashMap<>();

    @Override
    public synchronized boolean isLocked(UserId userId, long nowMillis) {
        Attempts attempts = attemptsByUser.get(Objects.requireNonNull(userId));
        if (attempts == null) {
            return false;
        }
        if (attempts.lockedUntil > nowMillis) {
            return true;
        }
        if (attempts.lockedUntil != 0) {
            attempts.failures.clear();
        }
        attempts.lockedUntil = 0;
        return false;
    }

    @Override
    public synchronized boolean recordFailure(
            UserId userId,
            long nowMillis,
            long windowMillis,
            int failureThreshold,
            long lockoutMillis) {
        Objects.requireNonNull(userId);
        Attempts attempts = attemptsByUser.computeIfAbsent(userId, ignored -> new Attempts());
        if (attempts.lockedUntil > nowMillis) {
            return true;
        }
        if (attempts.lockedUntil != 0) {
            attempts.failures.clear();
        }
        attempts.lockedUntil = 0;
        long cutoff = nowMillis - windowMillis;
        while (!attempts.failures.isEmpty() && attempts.failures.peekFirst() <= cutoff) {
            attempts.failures.removeFirst();
        }
        attempts.failures.addLast(nowMillis);
        if (attempts.failures.size() >= failureThreshold) {
            attempts.lockedUntil = Math.addExact(nowMillis, lockoutMillis);
            return true;
        }
        return false;
    }

    @Override
    public synchronized void reset(UserId userId) {
        attemptsByUser.remove(Objects.requireNonNull(userId));
    }

    private static final class Attempts {
        private final ArrayDeque<Long> failures = new ArrayDeque<>();
        private long lockedUntil;
    }
}
