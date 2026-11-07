package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.UserId;

public record LoginSession(UserId userId, String username, long loginTimestamp) {

    public LoginSession {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username must not be blank");
        }
        if (loginTimestamp <= 0) {
            throw new IllegalArgumentException("loginTimestamp must be positive");
        }
    }
}
