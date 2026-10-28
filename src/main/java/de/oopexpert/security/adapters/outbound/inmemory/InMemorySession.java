package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.ports.outbound.SessionPort;

import java.util.Optional;

public final class InMemorySession implements SessionPort {

    private final ThreadLocal<LoginSession> current = new ThreadLocal<>();

    @Override
    public void set(LoginSession session) {
        current.set(session);
    }

    @Override
    public Optional<LoginSession> get() {
        return Optional.ofNullable(current.get());
    }

    @Override
    public void clear() {
        current.remove();
    }
}
