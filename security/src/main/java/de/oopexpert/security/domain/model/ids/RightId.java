package de.oopexpert.security.domain.model.ids;

public record RightId(long value) {

    public RightId {
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }
}
