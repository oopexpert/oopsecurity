package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;

import java.util.Objects;

public record RightView(RightId id, String name) {

    public RightView {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
    }

    public AuthorityId authorityId() {
        return AuthorityId.of(id);
    }
}