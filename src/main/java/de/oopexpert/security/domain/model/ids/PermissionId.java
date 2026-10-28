package de.oopexpert.security.domain.model.ids;

public record PermissionId(long value) {

    public PermissionId {
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }
}
