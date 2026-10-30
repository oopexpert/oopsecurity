package de.oopexpert.security.ports.outbound;

import java.time.Duration;
import java.util.Optional;

/** Issues and restores opaque, expiring CLI session tokens. */
public interface SessionTokenPort {

    String issueToken(Duration lifetime);

    boolean authenticate(String token);

    void revoke(String token);

    Optional<String> currentToken();
}
