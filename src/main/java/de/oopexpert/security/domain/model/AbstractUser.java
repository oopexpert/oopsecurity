package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.SubjectId;

import java.util.Objects;

public abstract class AbstractUser {

    private final long id;
    private String name;

    protected AbstractUser(long id, String name) {
        if (id <= 0) {
            throw new IllegalArgumentException("id must be positive");
        }
        this.id = id;
        rename(name);
    }

    public final long getId() {
        return id;
    }

    public final String getName() {
        return name;
    }

    public final void rename(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        String normalized = name.trim();
        if (normalized.length() > 30) {
            throw new IllegalArgumentException("name must not exceed 30 characters");
        }
        this.name = normalized;
    }

    public abstract SubjectId getSubjectId();

    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        AbstractUser that = (AbstractUser) other;
        return id == that.id;
    }

    @Override
    public final int hashCode() {
        return Objects.hash(getClass(), id);
    }
}
