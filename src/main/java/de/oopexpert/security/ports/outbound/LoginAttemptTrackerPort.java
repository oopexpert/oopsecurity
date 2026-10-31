package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.ids.UserId;

/** Tracks failed login attempts without storing credentials. */
public interface LoginAttemptTrackerPort {

    boolean isLocked(UserId userId, long nowMillis);

    boolean recordFailure(
            UserId userId,
            long nowMillis,
            long windowMillis,
            int failureThreshold,
            long lockoutMillis);

    void reset(UserId userId);
}
