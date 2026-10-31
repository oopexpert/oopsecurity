package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecurityDomainException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Handles rights, roles, and the composition of role authorities. */
final class RightAndRoleHandler {

    private final UserRepositoryPort userRepository;
    private final RightRepositoryPort rightRepository;
    private final PermissionRepositoryPort permissionRepository;
    private final IdGeneratorPort idGenerator;
    private final AuthorizationPolicy authorizationPolicy;
    private final AdministrationPolicy administrationPolicy;
    private final SecurityAccessPolicy accessPolicy;
    private final UserValidation userValidation;
    private final SecuredObjectId rootTarget;
    private final AccessGuard guard;

    RightAndRoleHandler(
            UserRepositoryPort userRepository,
            RightRepositoryPort rightRepository,
            PermissionRepositoryPort permissionRepository,
            IdGeneratorPort idGenerator,
            AuthorizationPolicy authorizationPolicy,
            AdministrationPolicy administrationPolicy,
            SecurityAccessPolicy accessPolicy,
            UserValidation userValidation,
            SecuredObjectId rootTarget,
            AccessGuard guard) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.rightRepository = Objects.requireNonNull(rightRepository);
        this.permissionRepository = Objects.requireNonNull(permissionRepository);
        this.idGenerator = Objects.requireNonNull(idGenerator);
        this.authorizationPolicy = Objects.requireNonNull(authorizationPolicy);
        this.administrationPolicy = Objects.requireNonNull(administrationPolicy);
        this.accessPolicy = Objects.requireNonNull(accessPolicy);
        this.userValidation = Objects.requireNonNull(userValidation);
        this.rootTarget = Objects.requireNonNull(rootTarget);
        this.guard = Objects.requireNonNull(guard);
    }

    RightView createRight(CreateRightCommand command) {
        guard.require(SecurityAction.RIGHT_CREATE, rootTarget);
        userValidation.validateRightName(command.name());

        String name = command.name().trim();
        rightRepository.findRightByName(name).ifPresent(existing -> {
            throw new DomainInvariantException("Ein Recht mit dem Namen '" + name + "' existiert schon.");
        });

        Right right = new Right(idGenerator.nextRightId().value(), name);
        rightRepository.save(right);
        return ViewMapper.toView(right);
    }

    RightView renameRight(RenameRightCommand command) {
        guard.require(SecurityAction.RIGHT_UPDATE, rootTarget);
        Right right = requireRight(command.rightId());
        accessPolicy.assertRightModifiable(right);
        userValidation.validateRightName(command.name());
        String name = command.name().trim();
        rightRepository.findRightByName(name).ifPresent(existing -> {
            if (!existing.equals(right)) {
                throw new DomainInvariantException("Ein Recht mit dem Namen '" + name + "' existiert schon.");
            }
        });
        String previousName = right.getName();
        if (previousName.equals(name)) {
            return ViewMapper.toView(right);
        }
        right.rename(name);
        try {
            rightRepository.save(right);
        } catch (RuntimeException e) {
            right.rename(previousName);
            throw e;
        }
        return ViewMapper.toView(right);
    }

    void deleteRight(DeleteRightCommand command) {
        guard.require(SecurityAction.RIGHT_DELETE, rootTarget);
        Right right = requireRight(command.rightId());
        accessPolicy.assertRightModifiable(right);
        List<Permission> allPermissions = permissionRepository.findAll();
        Set<AbstractRight> affectedAuthorities = new LinkedHashSet<>();
        affectedAuthorities.add(right);
        for (Role role : rightRepository.findAllRoles()) {
            if (authorizationPolicy.effectiveRights(role).contains(right)) {
                affectedAuthorities.add(role);
            }
        }
        List<Permission> resultingPermissions = allPermissions.stream()
                .filter(permission -> !affectedAuthorities.contains(permission.getAuthority()))
                .toList();
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                userRepository.findAllGroups(),
                resultingPermissions);

        right.markDeleted();
        try {
            rightRepository.save(right);
        } catch (RuntimeException e) {
            right.restoreActive();
            throw e;
        }
    }

    Optional<RightView> getRight(RightId rightId) {
        guard.principal();
        if (!guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
            return Optional.empty();
        }
        return rightRepository.findRightById(rightId).map(ViewMapper::toView);
    }

    List<RightView> getRights() {
        List<RightView> result = new ArrayList<>();
        guard.principal();
        if (guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
            for (Right right : rightRepository.findAllRights()) {
                result.add(ViewMapper.toView(right));
            }
        }
        return result;
    }

    RoleView createRole(CreateRoleCommand command) {
        guard.require(SecurityAction.ROLE_CREATE, rootTarget);
        userValidation.validateRoleName(command.name());

        String name = command.name().trim();
        rightRepository.findRoleByName(name).ifPresent(existing -> {
            throw new DomainInvariantException("Eine Rolle mit dem Namen '" + name + "' existiert schon.");
        });

        Role role = new Role(idGenerator.nextRoleId().value(), name);
        rightRepository.save(role);
        return ViewMapper.toView(role);
    }

    RoleView renameRole(RenameRoleCommand command) {
        guard.require(SecurityAction.ROLE_UPDATE, rootTarget);
        Role role = requireRole(command.roleId());
        userValidation.validateRoleName(command.name());
        String name = command.name().trim();
        accessPolicy.assertRoleRenamable(role, name);
        rightRepository.findRoleByName(name).ifPresent(existing -> {
            if (!existing.equals(role)) {
                throw new DomainInvariantException("Eine Rolle mit dem Namen '" + name + "' existiert schon.");
            }
        });
        String previousName = role.getName();
        if (previousName.equals(name)) {
            return ViewMapper.toView(role);
        }
        role.rename(name);
        try {
            rightRepository.save(role);
        } catch (RuntimeException e) {
            role.rename(previousName);
            throw e;
        }
        return ViewMapper.toView(role);
    }

    void deleteRole(DeleteRoleCommand command) {
        guard.require(SecurityAction.ROLE_DELETE, rootTarget);
        Role role = requireRole(command.roleId());
        accessPolicy.assertRoleDeletable(role);
        List<Permission> allPermissions = permissionRepository.findAll();
        Set<AbstractRight> affectedAuthorities = new LinkedHashSet<>();
        affectedAuthorities.add(role);
        for (Role candidate : rightRepository.findAllRoles()) {
            if (authorizationPolicy.effectiveRights(candidate).contains(role)) {
                affectedAuthorities.add(candidate);
            }
        }
        List<Permission> resultingPermissions = allPermissions.stream()
                .filter(permission -> !affectedAuthorities.contains(permission.getAuthority()))
                .toList();
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                userRepository.findAllGroups(),
                resultingPermissions);

        role.markDeleted();
        try {
            rightRepository.save(role);
        } catch (RuntimeException e) {
            role.restoreActive();
            throw e;
        }
    }

    Optional<RoleView> getRole(RoleId roleId) {
        guard.principal();
        if (!guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
            return Optional.empty();
        }
        List<Role> activeRoles = rightRepository.findAllRoles();
        return rightRepository.findRoleById(roleId)
                .map(role -> activeRoleView(role, activeRoles));
    }

    List<RoleView> getRoles() {
        List<RoleView> result = new ArrayList<>();
        guard.principal();
        if (guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
            List<Role> activeRoles = rightRepository.findAllRoles();
            for (Role role : activeRoles) {
                result.add(activeRoleView(role, activeRoles));
            }
        }
        return result;
    }

    Map<String, RoleView> getRolesAsMap() {
        Map<String, RoleView> roles = new LinkedHashMap<>();
        for (RoleView role : getRoles()) {
            roles.put(role.name(), role);
        }
        return roles;
    }

    void addRightToRole(AddRightToRoleCommand command) {
        guard.require(SecurityAction.ROLE_RIGHT_ADD, rootTarget);
        Role role = requireRole(command.roleId());
        AbstractRight authority = requireAuthority(command.authorityId());
        accessPolicy.assertRoleModifiable(role);
        accessPolicy.assertNoEscalationForRoleChange(
                guard.principal(),
                role,
                authority,
                rootTarget,
                permissionRepository.findAll(),
                userRepository.findAllGroups());
        role.addRight(authority);
        rightRepository.save(role);
    }

    void removeRightFromRole(RemoveRightFromRoleCommand command) {
        guard.require(SecurityAction.ROLE_RIGHT_REMOVE, rootTarget);
        Role role = requireRole(command.roleId());
        AbstractRight authority = requireAuthority(command.authorityId());
        accessPolicy.assertRoleModifiable(role);
        accessPolicy.assertNoEscalationForRoleChange(
                guard.principal(),
                role,
                authority,
                rootTarget,
                permissionRepository.findAll(),
                userRepository.findAllGroups());

        boolean wasContained = role.getContainedRights().contains(authority);
        role.removeRight(authority);
        try {
            assertAdministratorRemains();
        } catch (SecurityDomainException e) {
            if (wasContained) {
                role.addRight(authority);
            }
            throw e;
        }
        rightRepository.save(role);
    }

    private void assertAdministratorRemains() {
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                userRepository.findAllGroups(),
                permissionRepository.findAll());
    }

    private Role requireRole(RoleId roleId) {
        Objects.requireNonNull(roleId, "roleId must not be null");
        return rightRepository.findRoleById(roleId)
                .orElseThrow(() -> new NotFoundException("Role", roleId));
    }

    private Right requireRight(RightId rightId) {
        Objects.requireNonNull(rightId, "rightId must not be null");
        return rightRepository.findRightById(rightId)
                .orElseThrow(() -> new NotFoundException("Right", rightId));
    }

    private AbstractRight requireAuthority(AuthorityId authorityId) {
        Objects.requireNonNull(authorityId, "authorityId must not be null");
        return rightRepository.findById(authorityId)
                .orElseThrow(() -> new NotFoundException("Authority", authorityId));
    }

    private RoleView activeRoleView(Role role, List<Role> activeRoles) {
        RoleView view = ViewMapper.toView(role);
        Set<AuthorityId> activeContained = new LinkedHashSet<>();
        for (AbstractRight right : role.getContainedRights()) {
            if (right.isDeleted()) {
                continue;
            }
            if (right instanceof Role containedRole && !activeRoles.contains(containedRole)) {
                continue;
            }
            activeContained.add(right.getAuthorityId());
        }
        return new RoleView(view.id(), view.name(), activeContained);
    }
}
