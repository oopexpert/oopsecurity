package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.List;
import java.util.Optional;

public interface PermissionRepositoryPort {

    /** Resolves the permission with Subject/Authority references from this repository's object graph. */
    Optional<Permission> findById(PermissionId permissionId);

    Optional<Permission> findByTriple(
            AbstractUser subject,
            AbstractRight authority,
            SecuredObjectId target);

    List<Permission> findBySubject(AbstractUser subject);

    /** Liefert alle gespeicherten Zuweisungen, auch wenn Subject/Authority inzwischen soft-deleted sind. */
    List<Permission> findAll();

    /** Persists a permission whose Subject and Authority references are canonical repository objects. */
    Permission save(Permission permission);

    void delete(Permission permission);
}
