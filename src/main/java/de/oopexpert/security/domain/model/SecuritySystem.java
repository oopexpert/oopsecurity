package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.SecuredObjectId;

public final class SecuritySystem implements SecuredObject {

    public static final long SYSTEM_ID = 1L;

    private final long id;

    public SecuritySystem() {
        this(SYSTEM_ID);
    }

    public SecuritySystem(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("id must be positive");
        }
        this.id = id;
    }

    @Override
    public long getId() {
        return id;
    }

    @Override
    public String getTypeId() {
        return SecuritySystem.class.getName();
    }

    public SecuredObjectId securedObjectId() {
        return SecuredObjectId.of(this);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SecuritySystem that)) {
            return false;
        }
        return id == that.id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }

    @Override
    public String toString() {
        return "SecuritySystem{id=" + id + "}";
    }
}
