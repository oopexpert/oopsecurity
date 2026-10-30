package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.Collection;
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

    public Set<AbstractRight> getActiveContainedRights() {
        Set<AbstractRight> active = new LinkedHashSet<>();
        collectActiveContainedRights(this, active, new LinkedHashSet<>());
        return Collections.unmodifiableSet(active);
    }

    private static void collectActiveContainedRights(
            Role role,
            Set<AbstractRight> active,
            Set<Role> visited) {
        if (!visited.add(role)) {
            return;
        }
        for (AbstractRight right : role.containedRights) {
            if (right.isDeleted()) {
                continue;
            }
            active.add(right);
            if (right instanceof Role nestedRole) {
                collectActiveContainedRights(nestedRole, active, visited);
            }
        }
    }

    public void addRight(AbstractRight right) {
        Objects.requireNonNull(right, "right must not be null");
        if (right.equals(this)) {
            throw new DomainInvariantException("Eine Rolle kann sich nicht selbst enthalten.");
        }
        if (right instanceof Role role && role.containsTransitively(this)) {
            throw new DomainInvariantException("Die Rollenzusammensetzung würde einen Zyklus erzeugen.");
        }
        containedRights.add(right);
    }

    public void removeRight(AbstractRight right) {
        containedRights.remove(right);
    }

    public void restoreContainedRights(Collection<AbstractRight> restoredRights) {
        containedRights.clear();
        containedRights.addAll(restoredRights);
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
