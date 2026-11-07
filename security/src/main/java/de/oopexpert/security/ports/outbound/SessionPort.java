package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.LoginSession;

import java.util.Optional;

public interface SessionPort {

    void set(LoginSession session);

    Optional<LoginSession> get();

    void clear();
}
