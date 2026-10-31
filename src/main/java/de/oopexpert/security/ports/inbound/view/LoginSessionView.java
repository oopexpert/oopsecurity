package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.UserId;

import java.util.Objects;

public record LoginSessionView(UserId userId, String username, long loginTimestamp) {

    public LoginSessionView {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(username, "username must not be null");
        if (username.isBlank()) {
            throw new IllegalArgumentException("username must not be blank");
        }
        if (loginTimestamp <= 0) {
            throw new IllegalArgumentException("loginTimestamp must be positive");
        }
    }
}
