package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryPermissionRepository implements PermissionRepositoryPort {

    private final InMemorySecurityDatabase database;

    public InMemoryPermissionRepository(InMemorySecurityDatabase database) {
        this.database = Objects.requireNonNull(database);
    }

    @Override
    public Optional<Permission> findById(PermissionId permissionId) {
        Objects.requireNonNull(permissionId, "permissionId must not be null");
        return Optional.ofNullable(database.permissions().get(permissionId.value()));
    }

    @Override
    public Optional<Permission> findByTriple(
            AbstractUser subject,
            AbstractRight authority,
            SecuredObjectId target) {
        Objects.requireNonNull(subject, "subject must not be null");
        Objects.requireNonNull(authority, "authority must not be null");
        Objects.requireNonNull(target, "target must not be null");
        return database.permissions().values().stream()
                .filter(permission -> permission.getSubject().equals(subject)
                        && permission.getAuthority().equals(authority)
                        && permission.getTarget().equals(target))
                .findFirst();
    }

    @Override
    public List<Permission> findBySubject(AbstractUser subject) {
        Objects.requireNonNull(subject, "subject must not be null");
        List<Permission> result = new ArrayList<>();
        for (Permission permission : database.permissions().values()) {
            if (permission.getSubject().equals(subject)) {
                result.add(permission);
            }
        }
        return result;
    }

    @Override
    public List<Permission> findAll() {
        return new ArrayList<>(database.permissions().values());
    }

    @Override
    public Permission save(Permission permission) {
        Objects.requireNonNull(permission, "permission must not be null");
        database.permissions().put(permission.getId().value(), permission);
        return permission;
    }

    @Override
    public void delete(Permission permission) {
        Objects.requireNonNull(permission, "permission must not be null");
        database.permissions().remove(permission.getId().value());
    }
}
