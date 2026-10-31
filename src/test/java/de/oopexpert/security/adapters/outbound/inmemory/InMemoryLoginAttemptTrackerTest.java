package de.oopexpert.security.adapters.outbound.inmemory;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.ids.UserId;
import org.junit.jupiter.api.Test;

class InMemoryLoginAttemptTrackerTest {

    @Test
    void locksAtThresholdAndExpiresAfterLockout() {
        InMemoryLoginAttemptTracker tracker = new InMemoryLoginAttemptTracker();
        UserId userId = new UserId(7);

        assertFalse(tracker.recordFailure(userId, 1_000L, 900L, 2, 500L));
        assertTrue(tracker.recordFailure(userId, 1_100L, 900L, 2, 500L));
        assertTrue(tracker.isLocked(userId, 1_599L));
        assertFalse(tracker.isLocked(userId, 1_600L));
        assertFalse(tracker.recordFailure(userId, 1_600L, 900L, 2, 500L));
    }

    @Test
    void failureOutsideWindowIsDiscardedAndResetClearsState() {
        InMemoryLoginAttemptTracker tracker = new InMemoryLoginAttemptTracker();
        UserId userId = new UserId(7);

        assertFalse(tracker.recordFailure(userId, 1_000L, 500L, 2, 500L));
        assertFalse(tracker.recordFailure(userId, 1_500L, 500L, 2, 500L));
        assertTrue(tracker.recordFailure(userId, 1_600L, 500L, 2, 500L));
        tracker.reset(userId);
        assertFalse(tracker.isLocked(userId, 1_600L));
        assertFalse(tracker.recordFailure(userId, 1_700L, 500L, 2, 500L));
    }
}
