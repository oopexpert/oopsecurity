package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Objects;

public record SecuredObjectView(SecuredObjectId id) {

    public SecuredObjectView {
        Objects.requireNonNull(id, "id must not be null");
    }
}
