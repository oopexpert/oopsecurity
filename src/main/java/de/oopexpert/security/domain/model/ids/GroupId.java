package de.oopexpert.security.domain.model.ids;

public record GroupId(long value) {

    public GroupId {
        if (value <= 0) {
            throw new IllegalArgumentException("value must be positive");
        }
    }
}
