package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.ids.UserId;

import java.time.Duration;
import java.util.Optional;

/** Issues and restores opaque, expiring CLI session tokens. */
public interface SessionTokenPort {

    String issueToken(Duration lifetime);

    boolean authenticate(String token);

    void revoke(String token);

    int revokeAllForUser(UserId userId);

    Optional<String> currentToken();
}
