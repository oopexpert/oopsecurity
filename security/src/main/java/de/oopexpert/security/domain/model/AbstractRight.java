package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;

import java.util.Objects;

public abstract class AbstractRight {

    private final long id;
    private String name;
    private boolean deleted;

    protected AbstractRight(long id, String name) {
        if (id <= 0) {
            throw new DomainInvariantException("Die Recht- oder Rollen-ID muss positiv sein.");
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

    public final boolean isDeleted() {
        return deleted;
    }

    public final void markDeleted() {
        deleted = true;
    }

    public final void restoreActive() {
        deleted = false;
    }

    public final void restoreState(String name, boolean deleted) {
        rename(name);
        this.deleted = deleted;
    }

    public final void rename(String name) {
        Objects.requireNonNull(name, "name must not be null");
        if (name.isBlank()) {
            throw new DomainInvariantException("Der Recht- oder Rollenname darf nicht leer sein.");
        }
        String normalized = name.trim();
        if (normalized.length() > 100) {
            throw new DomainInvariantException("Der Recht- oder Rollenname darf höchstens 100 Zeichen enthalten.");
        }
        this.name = normalized;
    }

    public abstract AuthorityId getAuthorityId();

    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        AbstractRight that = (AbstractRight) other;
        return id == that.id;
    }

    @Override
    public final int hashCode() {
        return Objects.hash(getClass(), id);
    }
}
