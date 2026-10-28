package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public record RoleView(RoleId id, String name, Set<AuthorityId> containedRights) {

    public RoleView {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        containedRights = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(containedRights)));
    }

    public AuthorityId authorityId() {
        return AuthorityId.of(id);
    }
}