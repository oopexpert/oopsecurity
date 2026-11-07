package de.oopexpert.security.domain.service;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Role;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class RightHierarchyResolver {

    public Set<AbstractRight> effectiveRights(AbstractRight authority) {
        Objects.requireNonNull(authority, "authority must not be null");
        Set<AbstractRight> result = new LinkedHashSet<>();
        collect(authority, result);
        return Collections.unmodifiableSet(result);
    }

    private void collect(AbstractRight right, Set<AbstractRight> result) {
        if (right.isDeleted()) {
            return;
        }
        if (!result.add(right)) {
            return;
        }
        if (right instanceof Role role) {
            for (AbstractRight contained : role.getContainedRights()) {
                collect(contained, result);
            }
        }
    }
}
