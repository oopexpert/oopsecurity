package de.oopexpert.security.domain.model.ids;

public record UserId(long value) {

    public UserId {
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }
}
