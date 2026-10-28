package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class Role extends AbstractRight {

    private final Set<AbstractRight> containedRights = new LinkedHashSet<>();

    public Role(long id, String name) {
        super(id, name);
    }

    public Set<AbstractRight> getContainedRights() {
        return Collections.unmodifiableSet(containedRights);
    }

    public void addRight(AbstractRight right) {
        Objects.requireNonNull(right, "right must not be null");
        if (right.equals(this)) {
            throw new DomainInvariantException("A role cannot contain itself.");
        }
        if (right instanceof Role role && role.containsTransitively(this)) {
            throw new DomainInvariantException("Adding the right would create a role cycle.");
        }
        containedRights.add(right);
    }

    public void removeRight(AbstractRight right) {
        containedRights.remove(right);
    }

    public boolean containsTransitively(AbstractRight candidate) {
        return containsTransitively(candidate, new LinkedHashSet<>());
    }

    private boolean containsTransitively(AbstractRight candidate, Set<String> visited) {
        for (AbstractRight right : containedRights) {
            if (right.equals(candidate)) {
                return true;
            }
            if (right instanceof Role role) {
                String key = role.getClass().getName() + ':' + role.getId();
                if (visited.add(key) && role.containsTransitively(candidate, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public AuthorityId getAuthorityId() {
        return AuthorityId.of(new RoleId(getId()));
    }

    @Override
    public String toString() {
        return "Role{id=" + getId() + ", name='" + getName() + "'}";
    }
}
