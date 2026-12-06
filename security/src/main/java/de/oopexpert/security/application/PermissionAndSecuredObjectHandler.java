package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.AuditDetails;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.AuthorityNotAllowedForTypeException;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.view.AllowedAuthorityView;
import de.oopexpert.security.ports.inbound.view.GrantableAuthoritiesView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.SecuredObjectView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.GrantableAuthoritiesPort;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

final class PermissionAndSecuredObjectHandler {

    private final UserRepositoryPort userRepository;
    private final RightRepositoryPort rightRepository;
    private final PermissionRepositoryPort permissionRepository;
    private final AllowedAuthoritiesPort allowedAuthorities;
    private final GrantableAuthoritiesPort grantableAuthorities;
    private final SecuredObjectResolverPort securedObjectResolver;
    private final IdGeneratorPort idGenerator;
    private final SubjectHierarchyResolver subjectHierarchyResolver;
    private final AuthorizationPolicy authorizationPolicy;
    private final AdministrationPolicy administrationPolicy;
    private final SecurityAccessPolicy accessPolicy;
    private final SecuredObjectId rootTarget;
    private final AccessGuard guard;
    private final AuditPort audit;
    private final ClockPort clock;

    PermissionAndSecuredObjectHandler(
            UserRepositoryPort userRepository,
            RightRepositoryPort rightRepository,
            PermissionRepositoryPort permissionRepository,
            AllowedAuthoritiesPort allowedAuthorities,
            GrantableAuthoritiesPort grantableAuthorities,
            SecuredObjectResolverPort securedObjectResolver,
            IdGeneratorPort idGenerator,
            SubjectHierarchyResolver subjectHierarchyResolver,
            AuthorizationPolicy authorizationPolicy,
            AdministrationPolicy administrationPolicy,
            SecurityAccessPolicy accessPolicy,
            SecuredObjectId rootTarget,
            AccessGuard guard,
            AuditPort audit,
            ClockPort clock) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.rightRepository = Objects.requireNonNull(rightRepository);
        this.permissionRepository = Objects.requireNonNull(permissionRepository);
        this.allowedAuthorities = Objects.requireNonNull(allowedAuthorities);
        this.grantableAuthorities = Objects.requireNonNull(grantableAuthorities);
        this.securedObjectResolver = Objects.requireNonNull(securedObjectResolver);
        this.idGenerator = Objects.requireNonNull(idGenerator);
        this.subjectHierarchyResolver = Objects.requireNonNull(subjectHierarchyResolver);
        this.authorizationPolicy = Objects.requireNonNull(authorizationPolicy);
        this.administrationPolicy = Objects.requireNonNull(administrationPolicy);
        this.accessPolicy = Objects.requireNonNull(accessPolicy);
        this.rootTarget = Objects.requireNonNull(rootTarget);
        this.guard = Objects.requireNonNull(guard);
        this.audit = Objects.requireNonNull(audit);
        this.clock = Objects.requireNonNull(clock);
    }

    void registerSecuredObject(RegisterSecuredObjectCommand command) {
        guard.require(SecurityAction.SECURED_OBJECT_REGISTER, rootTarget);
        SecuredObject securedObject = Objects.requireNonNull(command.securedObject(), "securedObject must not be null");
        SecuredObjectId securedObjectId = SecuredObjectId.of(securedObject);
        if (securedObjectResolver.resolve(securedObjectId).isPresent()) {
            throw new SecuredObjectAlreadyRegisteredException(securedObjectId);
        }
        securedObjectResolver.register(securedObject);
        auditMutation(SecurityAction.SECURED_OBJECT_REGISTER, securedObjectId);
    }

    void unregisterSecuredObject(UnregisterSecuredObjectCommand command) {
        guard.require(SecurityAction.SECURED_OBJECT_UNREGISTER, rootTarget);
        SecuredObjectId securedObjectId = Objects.requireNonNull(command.securedObjectId(), "securedObjectId must not be null");
        SecuredObject securedObject = securedObjectResolver.resolve(securedObjectId)
                .orElseThrow(() -> new NotFoundException("SecuredObject", securedObjectId));
        if (securedObject instanceof SecuritySystem || securedObject instanceof Group) {
            throw new SystemObjectProtectedException(securedObject.toString());
        }

        List<Permission> allPermissions = permissionRepository.findAll();
        List<Permission> remainingPermissions = allPermissions.stream()
                .filter(permission -> !permission.getTarget().equals(securedObjectId))
                .toList();
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                userRepository.findAllGroups(),
                remainingPermissions);

        for (Permission permission : allPermissions) {
            if (permission.getTarget().equals(securedObjectId)) {
                permissionRepository.delete(permission);
            }
        }
        securedObjectResolver.unregister(securedObjectId);
        auditMutation(SecurityAction.SECURED_OBJECT_UNREGISTER, securedObjectId);
    }

    PermissionView grantPermission(GrantPermissionCommand command) {
        guard.authenticateFor(SecurityAction.PERMISSION_GRANT, rootTarget);
        boolean rootScope = guard.isPermitted(SecurityAction.PERMISSION_GRANT, rootTarget);
        if (rootScope) {
            guard.require(SecurityAction.PERMISSION_GRANT, rootTarget);
        } else {
            guard.requireOnTarget(SecurityAction.PERMISSION_GRANT, rootTarget, command.target(), this::isRegistered);
        }
        AbstractUser subject = requireSubject(command.subjectId());
        AbstractRight authority = requireAuthority(command.authorityId());
        SecuredObjectId target = command.target();
        Objects.requireNonNull(target, "target must not be null");

        securedObjectResolver.resolve(target).orElseThrow(() -> new NotFoundException("SecuredObject", target));
        if (!allowedAuthorities.findAllowedAuthorities(target.typeId()).contains(authority.getAuthorityId())) {
            throw new AuthorityNotAllowedForTypeException(authority.getAuthorityId(), target.typeId());
        }
        if (!rootScope) {
            accessPolicy.assertWithinGrantCeiling(
                    guard.principal(), SecurityAction.PERMISSION_GRANT, authority, target, rootTarget,
                    grantableAuthorities.findGrantableAuthorities(target.typeId()),
                    permissionRepository.findAll(), userRepository.findAllGroups());
        }
        Optional<Permission> existing = permissionRepository.findByTriple(subject, authority, target);
        if (rootScope && existing.isPresent()) {
            return ViewMapper.toView(existing.get());
        }
        accessPolicy.assertNoEscalation(
                guard.principal(), authority, target, rootTarget,
                permissionRepository.findAll(), userRepository.findAllGroups());
        if (existing.isPresent()) {
            return ViewMapper.toView(existing.get());
        }

        Permission permission = new Permission(idGenerator.nextPermissionId(), subject, authority, target);
        Permission saved = permissionRepository.save(permission);
        auditPermissionMutation(SecurityAction.PERMISSION_GRANT, saved);
        return ViewMapper.toView(saved);
    }

    void revokePermission(PermissionId permissionId) {
        guard.authenticateFor(SecurityAction.PERMISSION_REVOKE, rootTarget);
        Objects.requireNonNull(permissionId, "permissionId must not be null");
        boolean rootScope = guard.isPermitted(SecurityAction.PERMISSION_REVOKE, rootTarget);
        Permission permission = requirePermissionToRevoke(permissionId, rootScope);
        List<User> allUsers = userRepository.findAllUsers();
        List<Group> allGroups = userRepository.findAllGroups();
        List<Permission> allPermissions = permissionRepository.findAll();
        if (!rootScope) {
            accessPolicy.assertWithinGrantCeiling(
                    guard.principal(), SecurityAction.PERMISSION_REVOKE, permission.getAuthority(),
                    permission.getTarget(), rootTarget,
                    grantableAuthorities.findGrantableAuthorities(permission.getTarget().typeId()),
                    allPermissions, allGroups);
        }
        accessPolicy.assertNoEscalation(
                guard.principal(), permission.getAuthority(), permission.getTarget(), rootTarget, allPermissions, allGroups);
        administrationPolicy.assertCanRevoke(permission, allUsers, allGroups, allPermissions);
        permissionRepository.delete(permission);
        auditPermissionMutation(SecurityAction.PERMISSION_REVOKE, permission);
    }

    /**
     * Wurzelrecht: wie 1.0.0 (unbekannte Berechtigung ist {@link NotFoundException}). Sonst nur mit Recht auf dem
     * Ziel der Berechtigung; unbekannte und fremde Berechtigung sind dabei nicht unterscheidbar.
     */
    private Permission requirePermissionToRevoke(PermissionId permissionId, boolean rootScope) {
        if (rootScope) {
            guard.require(SecurityAction.PERMISSION_REVOKE, rootTarget);
            return requirePermission(permissionId);
        }
        Optional<Permission> found = permissionRepository.findById(permissionId);
        return requirePermissionToRevokeOnTarget(found);
    }

    private Permission requirePermissionToRevokeOnTarget(Optional<Permission> found) {
        guard.requireOnTarget(
                SecurityAction.PERMISSION_REVOKE, rootTarget, found.map(Permission::getTarget).orElse(null));
        // requireOnTarget rejects a missing permission before returning, preserving the non-disclosing denial.
        return found.orElseThrow(() -> new AccessDeniedException(SecurityAction.PERMISSION_REVOKE.name()));
    }

    private boolean isRegistered(SecuredObjectId securedObjectId) {
        return securedObjectResolver.resolve(securedObjectId).isPresent();
    }

    Optional<PermissionView> getPermission(SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target) {
        guard.authenticateFor(SecurityAction.PERMISSION_READ, rootTarget);
        ReadScope readScope = requirePermissionReadScope(subjectId, target, true);
        Optional<AbstractUser> foundSubject = userRepository.findById(subjectId);
        if (readScope.filtered() && foundSubject.isEmpty()) {
            requireAuthority(authorityId);
            return Optional.empty();
        }
        AbstractUser subject = foundSubject.orElseThrow(() -> new NotFoundException("Subject", subjectId));
        AbstractRight authority = requireAuthority(authorityId);
        return permissionRepository.findByTriple(subject, authority, target)
                .filter(permission -> !permission.getAuthority().isDeleted())
                .map(ViewMapper::toView);
    }

    List<PermissionView> getPermissions(SubjectId subjectId) {
        guard.authenticateFor(SecurityAction.PERMISSION_READ, rootTarget);
        ReadScope readScope = requirePermissionReadScope(subjectId, null, false);
        if (readScope.filtered() && !userRepository.findById(subjectId).isPresent()) {
            return List.of();
        }
        AbstractUser subject = requireSubject(subjectId);
        List<PermissionView> result = new ArrayList<>();
        for (Permission permission : permissionRepository.findBySubject(subject)) {
            if (!permission.getAuthority().isDeleted()
                    && (!readScope.filtered() || readScope.targets().contains(permission.getTarget()))) {
                result.add(ViewMapper.toView(permission));
            }
        }
        return result;
    }

    List<PermissionView> getEffectivePermissions(SubjectId subjectId) {
        requireReadAccessTo(subjectId);
        AbstractUser subject = requireSubject(subjectId);
        List<Group> allGroups = userRepository.findAllGroups();
        Set<AbstractUser> effectiveSubjects = subjectHierarchyResolver.effectiveSubjects(subject, allGroups);
        List<PermissionView> result = new ArrayList<>();
        for (Permission permission : permissionRepository.findAll()) {
            if (effectiveSubjects.contains(permission.getSubject()) && !permission.getAuthority().isDeleted()) {
                result.add(ViewMapper.toView(permission));
            }
        }
        return result;
    }

    boolean hasPermission(SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target) {
        requireReadAccessTo(subjectId);
        AbstractUser subject = requireSubject(subjectId);
        AbstractRight authority = requireAuthority(authorityId);
        return authorizationPolicy.isPermitted(
                subject, authority, target, permissionRepository.findAll(), userRepository.findAllGroups());
    }

    List<SecuredObjectView> getPermittedSecuredObjects(
            SubjectId subjectId,
            AuthorityId authorityId,
            Class<? extends SecuredObject> securedObjectType) {
        requireReadAccessTo(subjectId);
        AbstractUser subject = requireSubject(subjectId);
        AbstractRight authority = requireAuthority(authorityId);
        List<Group> allGroups = userRepository.findAllGroups();
        List<Permission> allPermissions = permissionRepository.findAll();
        Map<SecuredObjectId, SecuredObjectView> permitted = new LinkedHashMap<>();
        for (Permission permission : allPermissions) {
            SecuredObjectId target = permission.getTarget();
            if (!target.typeId().equals(securedObjectType.getName())) {
                continue;
            }
            if (!authorizationPolicy.isPermitted(subject, authority, target, allPermissions, allGroups)) {
                continue;
            }
            securedObjectResolver.resolve(target)
                    .filter(securedObjectType::isInstance)
                    .ifPresent(securedObject -> permitted.put(target, new SecuredObjectView(target)));
        }
        return new ArrayList<>(permitted.values());
    }

    List<UserView> getUsersWithAuthority(AuthorityId authorityId, SecuredObjectId target) {
        guard.authenticateFor(SecurityAction.PERMISSION_READ, rootTarget);
        boolean rootScope = guard.isPermitted(SecurityAction.PERMISSION_READ, rootTarget);
        if (rootScope) {
            guard.require(SecurityAction.PERMISSION_READ, rootTarget);
        } else {
            guard.requireOnTarget(SecurityAction.PERMISSION_READ, rootTarget, target, this::isRegistered);
        }
        AbstractRight authority = requireAuthority(authorityId);
        List<Group> allGroups = userRepository.findAllGroups();
        List<Permission> allPermissions = permissionRepository.findAll();
        List<UserView> result = new ArrayList<>();
        for (User user : userRepository.findAllUsers()) {
            if (authorizationPolicy.isPermitted(user, authority, target, allPermissions, allGroups)) {
                result.add(ViewMapper.toView(user));
            }
        }
        return result;
    }

    List<AllowedAuthorityView> getAllowedAuthorities(String typeId) {
        guard.require(SecurityAction.ALLOWED_AUTHORITIES_READ, rootTarget);
        String securedTypeId = Objects.requireNonNull(typeId, "typeId must not be null");
        if (securedTypeId.isBlank()) {
            throw new DomainInvariantException("Der gesicherte Objekttyp darf nicht leer sein.");
        }
        return allowedAuthorities.findAllowedAuthorities(securedTypeId).stream()
                .map(authorityId -> findActiveAuthority(authorityId)
                        .map(authority -> new AllowedAuthorityView(authority.getAuthorityId(), authority.getName())))
                .flatMap(Optional::stream)
                .sorted(java.util.Comparator.comparing(AllowedAuthorityView::name)
                        .thenComparing(view -> view.authorityId().type().name())
                        .thenComparingLong(view -> view.authorityId().value()))
                .toList();
    }

    void setAllowedAuthorities(SetAllowedAuthoritiesCommand command) {
        guard.require(SecurityAction.ALLOWED_AUTHORITIES_SET, rootTarget);
        Objects.requireNonNull(command, "command must not be null");
        String typeId = Objects.requireNonNull(command.typeId(), "typeId must not be null");
        if (typeId.isBlank()) {
            throw new DomainInvariantException("Der gesicherte Objekttyp darf nicht leer sein.");
        }
        Set<AuthorityId> authorityIds = Set.copyOf(
                Objects.requireNonNull(command.authorityIds(), "authorityIds must not be null"));
        for (AuthorityId authorityId : authorityIds) {
            requireAuthority(authorityId);
        }
        allowedAuthorities.setAllowedAuthorities(typeId, authorityIds);
        audit.publish(new AuditEvent(clock.currentTimeMillis(), guard.principal().getName(),
                SecurityAction.ALLOWED_AUTHORITIES_SET.name(), typeId, AuditEvent.Outcome.SUCCESS));
    }

    List<GrantableAuthoritiesView> getGrantableAuthorities(String typeId) {
        guard.require(SecurityAction.GRANTABLE_AUTHORITIES_READ, rootTarget);
        String securedTypeId = requireTypeId(typeId);
        return grantableAuthorities.findGrantableAuthorities(securedTypeId).entrySet().stream()
                .map(entry -> rightRepository.findRoleById(entry.getKey())
                        .filter(role -> !role.isDeleted())
                        .map(role -> toGrantableAuthoritiesView(role, securedTypeId, entry.getValue())))
                .flatMap(Optional::stream)
                .sorted(java.util.Comparator.comparing(GrantableAuthoritiesView::holderRoleName)
                        .thenComparing(view -> view.holderRoleId().value()))
                .toList();
    }

    void setGrantableAuthorities(SetGrantableAuthoritiesCommand command) {
        guard.require(SecurityAction.GRANTABLE_AUTHORITIES_SET, rootTarget);
        Objects.requireNonNull(command, "command must not be null");
        RoleId holderRoleId = Objects.requireNonNull(command.holderRoleId(), "holderRoleId must not be null");
        String typeId = requireTypeId(command.typeId());
        requireActiveRole(holderRoleId);
        Set<AuthorityId> authorityIds = Set.copyOf(
                Objects.requireNonNull(command.authorityIds(), "authorityIds must not be null"));
        for (AuthorityId authorityId : authorityIds) {
            requireAuthority(authorityId);
        }
        grantableAuthorities.setGrantableAuthorities(holderRoleId, typeId, authorityIds);
        audit.publish(new AuditEvent(clock.currentTimeMillis(), guard.principal().getName(),
                SecurityAction.GRANTABLE_AUTHORITIES_SET.name(), typeId, AuditEvent.Outcome.SUCCESS));
    }

    void clearGrantableAuthorities(ClearGrantableAuthoritiesCommand command) {
        guard.require(SecurityAction.GRANTABLE_AUTHORITIES_CLEAR, rootTarget);
        Objects.requireNonNull(command, "command must not be null");
        RoleId holderRoleId = Objects.requireNonNull(command.holderRoleId(), "holderRoleId must not be null");
        String typeId = requireTypeId(command.typeId());
        requireActiveRole(holderRoleId);
        grantableAuthorities.clearGrantableAuthorities(holderRoleId, typeId);
        audit.publish(new AuditEvent(clock.currentTimeMillis(), guard.principal().getName(),
                SecurityAction.GRANTABLE_AUTHORITIES_CLEAR.name(), typeId, AuditEvent.Outcome.SUCCESS));
    }

    private GrantableAuthoritiesView toGrantableAuthoritiesView(
            Role holderRole, String typeId, Set<AuthorityId> authorityIds) {
        List<AllowedAuthorityView> authorities = authorityIds.stream()
                .map(authorityId -> findActiveAuthority(authorityId)
                        .map(authority -> new AllowedAuthorityView(authority.getAuthorityId(), authority.getName())))
                .flatMap(Optional::stream)
                .sorted(java.util.Comparator.comparing(AllowedAuthorityView::name)
                        .thenComparing(view -> view.authorityId().type().name())
                        .thenComparingLong(view -> view.authorityId().value()))
                .toList();
        return new GrantableAuthoritiesView(new RoleId(holderRole.getId()), holderRole.getName(), typeId, authorities);
    }

    private Role requireActiveRole(RoleId roleId) {
        return rightRepository.findRoleById(roleId)
                .filter(role -> !role.isDeleted())
                .orElseThrow(() -> new NotFoundException("Role", roleId));
    }

    private String requireTypeId(String typeId) {
        String securedTypeId = Objects.requireNonNull(typeId, "typeId must not be null");
        if (securedTypeId.isBlank()) {
            throw new DomainInvariantException("Der gesicherte Objekttyp darf nicht leer sein.");
        }
        return securedTypeId;
    }

    private void requireReadAccessTo(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        User principal = guard.principal();
        if (!subjectId.equals(principal.getSubjectId())) {
            guard.require(SecurityAction.PERMISSION_READ, rootTarget);
        }
    }

    private ReadScope requirePermissionReadScope(
            SubjectId subjectId, SecuredObjectId target, boolean singleTargetQuery) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        User principal = guard.principal();
        if (subjectId.equals(principal.getSubjectId())) {
            return ReadScope.unfiltered();
        }
        boolean rootScope = guard.isPermitted(SecurityAction.PERMISSION_READ, rootTarget);
        if (rootScope) {
            guard.require(SecurityAction.PERMISSION_READ, rootTarget);
            return ReadScope.unfiltered();
        }
        if (singleTargetQuery) {
            guard.requireOnTarget(SecurityAction.PERMISSION_READ, rootTarget, target, this::isRegistered);
            return ReadScope.filteredTo(Set.of(target));
        }
        Set<SecuredObjectId> readableTargets = guard.permittedTargets(SecurityAction.PERMISSION_READ);
        if (readableTargets.isEmpty()) {
            // Deliberately invoke the guard to record exactly one DENIED audit event for this empty result.
            guard.require(SecurityAction.PERMISSION_READ, rootTarget);
        }
        return ReadScope.filteredTo(readableTargets);
    }

    private record ReadScope(boolean filtered, Set<SecuredObjectId> targets) {

        private static ReadScope unfiltered() {
            return new ReadScope(false, Set.of());
        }

        private static ReadScope filteredTo(Set<SecuredObjectId> targets) {
            return new ReadScope(true, Set.copyOf(targets));
        }
    }

    private AbstractUser requireSubject(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        return userRepository.findById(subjectId).orElseThrow(() -> new NotFoundException("Subject", subjectId));
    }

    private AbstractRight requireAuthority(AuthorityId authorityId) {
        Objects.requireNonNull(authorityId, "authorityId must not be null");
        return findActiveAuthority(authorityId).orElseThrow(() -> new NotFoundException("Authority", authorityId));
    }

    private Optional<AbstractRight> findActiveAuthority(AuthorityId authorityId) {
        Optional<AbstractRight> authority = rightRepository.findById(authorityId);
        if (authority.isPresent()) {
            return authority.filter(value -> !value.isDeleted());
        }
        return authorityId.isRight()
                ? rightRepository.findRightById(authorityId.asRightId()).map(right -> (AbstractRight) right)
                        .filter(value -> !value.isDeleted())
                : rightRepository.findRoleById(authorityId.asRoleId()).map(role -> (AbstractRight) role)
                        .filter(value -> !value.isDeleted());
    }

    private Permission requirePermission(PermissionId permissionId) {
        Objects.requireNonNull(permissionId, "permissionId must not be null");
        return permissionRepository.findById(permissionId).orElseThrow(() -> new NotFoundException("Permission", permissionId));
    }

    private void auditMutation(SecurityAction action, SecuredObjectId target) {
        audit.publish(new AuditEvent(
                clock.currentTimeMillis(),
                guard.principal().getName(),
                action.name(),
                target.typeId() + "#" + target.id(),
                AuditEvent.Outcome.SUCCESS));
    }

    private void auditPermissionMutation(SecurityAction action, Permission permission) {
        AbstractUser subject = permission.getSubject();
        AbstractRight authority = permission.getAuthority();
        String subjectType = subject.getSubjectId().type().name();
        String authorityType = authority.getAuthorityId().type().name();
        String details = AuditDetails.of(
                "subject", subjectType + "#" + subject.getId() + " " + subject.getName(),
                "authority", authorityType + "#" + authority.getId() + " " + authority.getName());
        SecuredObjectId target = permission.getTarget();
        audit.publish(new AuditEvent(
                clock.currentTimeMillis(),
                guard.principal().getName(),
                action.name(),
                target.typeId() + "#" + target.id(),
                AuditEvent.Outcome.SUCCESS,
                details));
    }
}
