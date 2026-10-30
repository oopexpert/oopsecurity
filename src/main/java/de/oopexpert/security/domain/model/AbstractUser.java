package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;

import java.util.Objects;

public abstract class AbstractUser {

    private final long id;
    private String name;

    protected AbstractUser(long id, String name) {
        if (id <= 0) {
            throw new DomainInvariantException("Die Benutzer- oder Gruppen-ID muss positiv sein.");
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
        Objects.requireNonNull(name, "name must not be null");
        if (name.isBlank()) {
            throw new DomainInvariantException("Der Benutzer- oder Gruppenname darf nicht leer sein.");
        }
        String normalized = name.trim();
        if (normalized.length() > 30) {
            throw new DomainInvariantException("Der Benutzer- oder Gruppenname darf höchstens 30 Zeichen enthalten.");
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
