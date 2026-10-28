package de.oopexpert.security.domain.model.ids;

public record RoleId(long value) {

    public RoleId {
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }
}
