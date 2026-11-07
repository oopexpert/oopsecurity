package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AuthorityNotAllowedForTypeException;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.view.AllowedAuthorityView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.SecuredObjectView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.ClockPort;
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
        guard.require(SecurityAction.PERMISSION_GRANT, rootTarget);
        AbstractUser subject = requireSubject(command.subjectId());
        AbstractRight authority = requireAuthority(command.authorityId());
        SecuredObjectId target = command.target();
        Objects.requireNonNull(target, "target must not be null");

        securedObjectResolver.resolve(target).orElseThrow(() -> new NotFoundException("SecuredObject", target));
        if (!allowedAuthorities.findAllowedAuthorities(target.typeId()).contains(authority.getAuthorityId())) {
            throw new AuthorityNotAllowedForTypeException(authority.getAuthorityId(), target.typeId());
        }
        Optional<Permission> existing = permissionRepository.findByTriple(subject, authority, target);
        if (existing.isPresent()) {
            return ViewMapper.toView(existing.get());
        }
        accessPolicy.assertNoEscalation(
                guard.principal(), authority, target, rootTarget,
                permissionRepository.findAll(), userRepository.findAllGroups());

        Permission permission = new Permission(idGenerator.nextPermissionId(), subject, authority, target);
        return ViewMapper.toView(permissionRepository.save(permission));
    }

    void revokePermission(PermissionId permissionId) {
        guard.require(SecurityAction.PERMISSION_REVOKE, rootTarget);
        Permission permission = requirePermission(permissionId);
        List<User> allUsers = userRepository.findAllUsers();
        List<Group> allGroups = userRepository.findAllGroups();
        List<Permission> allPermissions = permissionRepository.findAll();
        accessPolicy.assertNoEscalation(
                guard.principal(), permission.getAuthority(), permission.getTarget(), rootTarget, allPermissions, allGroups);
        administrationPolicy.assertCanRevoke(permission, allUsers, allGroups, allPermissions);
        permissionRepository.delete(permission);
    }

    Optional<PermissionView> getPermission(SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target) {
        requireReadAccessTo(subjectId);
        AbstractUser subject = requireSubject(subjectId);
        AbstractRight authority = requireAuthority(authorityId);
        return permissionRepository.findByTriple(subject, authority, target)
                .filter(permission -> !permission.getAuthority().isDeleted())
                .map(ViewMapper::toView);
    }

    List<PermissionView> getPermissions(SubjectId subjectId) {
        requireReadAccessTo(subjectId);
        AbstractUser subject = requireSubject(subjectId);
        List<PermissionView> result = new ArrayList<>();
        for (Permission permission : permissionRepository.findBySubject(subject)) {
            if (!permission.getAuthority().isDeleted()) {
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
        guard.require(SecurityAction.PERMISSION_READ, rootTarget);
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

    private void requireReadAccessTo(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        User principal = guard.principal();
        if (!subjectId.equals(principal.getSubjectId())) {
            guard.require(SecurityAction.PERMISSION_READ, rootTarget);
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
}
