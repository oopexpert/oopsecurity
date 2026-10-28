package de.oopexpert.security.domain.model.ids;

import de.oopexpert.security.domain.model.SecuredObject;

import java.util.Objects;

public record SecuredObjectId(long id, String typeId) {

    public SecuredObjectId {
        if (id <= 0) {
            throw new IllegalArgumentException("id must be positive");
        }
        if (typeId == null || typeId.isBlank()) {
            throw new IllegalArgumentException("typeId must not be blank");
        }
    }

    public static SecuredObjectId of(SecuredObject securedObject) {
        Objects.requireNonNull(securedObject, "securedObject must not be null");
        return new SecuredObjectId(securedObject.getId(), securedObject.getTypeId());
    }
}
