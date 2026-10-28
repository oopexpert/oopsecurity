package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryRightRepository implements RightRepositoryPort {

    private final InMemorySecurityDatabase database;

    public InMemoryRightRepository(InMemorySecurityDatabase database) {
        this.database = Objects.requireNonNull(database);
    }

    @Override
    public Optional<AbstractRight> findById(AuthorityId authorityId) {
        Objects.requireNonNull(authorityId, "authorityId must not be null");
        return switch (authorityId.type()) {
            case RIGHT -> Optional.<AbstractRight>ofNullable(database.rights().get(authorityId.value()));
            case ROLE -> Optional.<AbstractRight>ofNullable(database.roles().get(authorityId.value()));
        };
    }

    @Override
    public Optional<Right> findRightById(RightId rightId) {
        Objects.requireNonNull(rightId, "rightId must not be null");
        return Optional.ofNullable(database.rights().get(rightId.value()));
    }

    @Override
    public Optional<Role> findRoleById(RoleId roleId) {
        Objects.requireNonNull(roleId, "roleId must not be null");
        return Optional.ofNullable(database.roles().get(roleId.value()));
    }

    @Override
    public Optional<Right> findRightByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return database.rights().values().stream()
                .filter(right -> right.getName().equals(name))
                .findFirst();
    }

    @Override
    public Optional<Role> findRoleByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return database.roles().values().stream()
                .filter(role -> role.getName().equals(name))
                .findFirst();
    }

    @Override
    public List<Right> findAllRights() {
        return new ArrayList<>(database.rights().values());
    }

    @Override
    public List<Role> findAllRoles() {
        return new ArrayList<>(database.roles().values());
    }

    @Override
    public void save(AbstractRight authority) {
        Objects.requireNonNull(authority, "authority must not be null");
        if (authority instanceof Right right) {
            database.rights().put(right.getId(), right);
            return;
        }
        if (authority instanceof Role role) {
            database.roles().put(role.getId(), role);
            return;
        }
        throw new IllegalArgumentException("Unsupported authority type: " + authority.getClass());
    }

    @Override
    public void delete(AbstractRight authority) {
        Objects.requireNonNull(authority, "authority must not be null");
        if (authority instanceof Right right) {
            database.rights().remove(right.getId());
            return;
        }
        if (authority instanceof Role role) {
            database.roles().remove(role.getId());
            return;
        }
        throw new IllegalArgumentException("Unsupported authority type: " + authority.getClass());
    }
}
