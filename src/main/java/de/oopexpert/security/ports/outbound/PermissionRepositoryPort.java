package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.List;
import java.util.Optional;

public interface PermissionRepositoryPort {

    Optional<Permission> findById(PermissionId permissionId);

    Optional<Permission> findByTriple(
            AbstractUser subject,
            AbstractRight authority,
            SecuredObjectId target);

    List<Permission> findBySubject(AbstractUser subject);

    List<Permission> findAll();

    Permission save(Permission permission);

    void delete(Permission permission);
}
