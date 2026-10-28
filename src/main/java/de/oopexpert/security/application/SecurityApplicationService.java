package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecurityDomainException;
import de.oopexpert.security.domain.model.exception.UserAlreadyExistsException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

/**
 * Setzt den Use Case um. Die Verwaltung schuetzt sich selbst: Jede Operation ausser Login, Logout,
 * aktueller Sitzung und Passwortwechsel laeuft ueber den {@link AccessGuard}, der dasselbe Rechtemodell
 * verwendet wie die Konsumenten der Bibliothek. Mutationen und Pruefungen sind per Lese-/Schreibsperre atomar.
 */
public final class SecurityApplicationService implements SecurityUseCase {

    private final UserRepositoryPort userRepository;
    private final RightRepositoryPort rightRepository;
    private final PermissionRepositoryPort permissionRepository;
    private final SecuredObjectResolverPort securedObjectResolver;
    private final PasswordHasherPort passwordHasher;
    private final IdGeneratorPort idGenerator;
    private final SessionPort session;
    private final SubjectHierarchyResolver subjectHierarchyResolver;
    private final AuthorizationPolicy authorizationPolicy;
    private final AdministrationPolicy administrationPolicy;
    private final UserValidation userValidation;
    private final SecuredObjectId rootTarget;
    private final AccessGuard guard;
    private final SecurityAccessPolicy accessPolicy;
    private final AuditPort audit;
    private final ClockPort clock;

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private volatile String dummyPasswordHash;

    public SecurityApplicationService(
            UserRepositoryPort userRepository,
            RightRepositoryPort rightRepository,
            PermissionRepositoryPort permissionRepository,
            SecuredObjectResolverPort securedObjectResolver,
            PasswordHasherPort passwordHasher,
            IdGeneratorPort idGenerator,
            SessionPort session,
            SubjectHierarchyResolver subjectHierarchyResolver,
            AuthorizationPolicy authorizationPolicy,
            AdministrationPolicy administrationPolicy,
            UserValidation userValidation,
            SecuredObjectId rootTarget,
            AccessGuard guard,
            SecurityAccessPolicy accessPolicy,
            AuditPort audit,
            ClockPort clock) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.rightRepository = Objects.requireNonNull(rightRepository);
        this.permissionRepository = Objects.requireNonNull(permissionRepository);
        this.securedObjectResolver = Objects.requireNonNull(securedObjectResolver);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.idGenerator = Objects.requireNonNull(idGenerator);
        this.session = Objects.requireNonNull(session);
        this.subjectHierarchyResolver = Objects.requireNonNull(subjectHierarchyResolver);
        this.authorizationPolicy = Objects.requireNonNull(authorizationPolicy);
        this.administrationPolicy = Objects.requireNonNull(administrationPolicy);
        this.userValidation = Objects.requireNonNull(userValidation);
        this.rootTarget = Objects.requireNonNull(rootTarget);
        this.guard = Objects.requireNonNull(guard);
        this.accessPolicy = Objects.requireNonNull(accessPolicy);
        this.audit = Objects.requireNonNull(audit);
        this.clock = Objects.requireNonNull(clock);
    }

    // ---- Benutzer ----

    @Override
    public UserView createUser(CreateUserCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            guard.require(SecurityAction.USER_CREATE, rootTarget);
            userValidation.validateUsername(command.username());
            userValidation.validatePassword(command.password());

            String username = command.username().trim();
            userRepository.findUserByUsername(username).ifPresent(existing -> {
                throw new UserAlreadyExistsException(username);
            });

            User user = new User(
                    idGenerator.nextUserId().value(),
                    username,
                    passwordHasher.hash(command.password()));
            userRepository.save(user);
            return ViewMapper.toView(user);
        });
    }

    @Override
    public UserView updateUser(UpdateUserCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            guard.require(SecurityAction.USER_UPDATE, rootTarget);
            User user = requireUser(command.userId());
            userValidation.validateUsername(command.username());

            String username = command.username().trim();
            accessPolicy.assertUserRenamable(user, username);
            userRepository.findUserByUsername(username).ifPresent(existing -> {
                if (!existing.equals(user)) {
                    throw new UserAlreadyExistsException(username);
                }
            });

            user.rename(username);
            if (command.newPassword() != null) {
                userValidation.validatePassword(command.newPassword());
                String hash = passwordHasher.hash(command.newPassword());
                if (user.equals(guard.principal())) {
                    user.changePassword(hash);
                } else {
                    user.setPasswordHash(hash);
                    user.requirePasswordChange();
                }
            }
            userRepository.save(user);
            return ViewMapper.toView(user);
        });
    }

    @Override
    public void deleteUser(UserId userId) {
        writeAction(() -> {
            guard.require(SecurityAction.USER_DELETE, rootTarget);
            User user = requireUser(userId);
            accessPolicy.assertUserDeletable(user);
            List<User> allUsers = userRepository.findAllUsers();
            List<Group> allGroups = userRepository.findAllGroups();
            List<Permission> allPermissions = permissionRepository.findAll();

            Set<SecuredObjectId> administratorTargets = new LinkedHashSet<>();
            for (Permission permission : allPermissions) {
                if (administrationPolicy.isAdministrator(user, permission.getTarget(), allPermissions, allGroups)) {
                    administratorTargets.add(permission.getTarget());
                }
            }
            for (SecuredObjectId target : administratorTargets) {
                administrationPolicy.assertNotLastAdministrator(user, target, allUsers, allGroups, allPermissions);
            }

            for (Group group : allGroups) {
                if (group.getMembers().contains(user)) {
                    group.removeMember(user);
                    userRepository.save(group);
                }
            }

            for (Permission permission : allPermissions) {
                if (permission.getSubject().equals(user)) {
                    permissionRepository.delete(permission);
                }
            }

            userRepository.delete(user);
        });
    }

    @Override
    public Optional<UserView> getUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return read(() -> {
            User principal = guard.principal();
            if (!guard.isPermitted(SecurityAction.USER_READ, rootTarget) && !userId.equals(idOf(principal))) {
                return Optional.<UserView>empty();
            }
            return userRepository.findUserById(userId).map(ViewMapper::toView);
        });
    }

    @Override
    public List<UserView> getUsers() {
        return read(() -> {
            User principal = guard.principal();
            List<UserView> result = new ArrayList<>();
            if (guard.isPermitted(SecurityAction.USER_READ, rootTarget)) {
                for (User user : userRepository.findAllUsers()) {
                    result.add(ViewMapper.toView(user));
                }
            } else {
                userRepository.findUserById(idOf(principal)).ifPresent(user -> result.add(ViewMapper.toView(user)));
            }
            return result;
        });
    }

    // ---- Gruppen ----

    @Override
    public GroupView createGroup(CreateGroupCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            guard.require(SecurityAction.GROUP_CREATE, rootTarget);
            userValidation.validateGroupName(command.name());

            String name = command.name().trim();
            userRepository.findGroupByName(name).ifPresent(existing -> {
                throw new DomainInvariantException("Eine Gruppe mit dem Namen '" + name + "' existiert schon.");
            });

            Group group = new Group(idGenerator.nextGroupId().value(), name);
            userRepository.save(group);
            return ViewMapper.toView(group);
        });
    }

    @Override
    public Optional<GroupView> getGroup(GroupId groupId) {
        Objects.requireNonNull(groupId, "groupId must not be null");
        return read(() -> {
            User principal = guard.principal();
            Optional<Group> group = userRepository.findGroupById(groupId);
            if (group.isEmpty()) {
                return Optional.<GroupView>empty();
            }
            if (guard.isPermitted(SecurityAction.GROUP_READ, rootTarget)
                    || subjectHierarchyResolver
                            .effectiveSubjects(principal, userRepository.findAllGroups())
                            .contains(group.get())) {
                return Optional.of(ViewMapper.toView(group.get()));
            }
            return Optional.<GroupView>empty();
        });
    }

    @Override
    public List<GroupView> getGroups() {
        return read(() -> {
            User principal = guard.principal();
            List<Group> allGroups = userRepository.findAllGroups();
            boolean all = guard.isPermitted(SecurityAction.GROUP_READ, rootTarget);
            Set<AbstractUser> own = all
                    ? Set.of()
                    : subjectHierarchyResolver.effectiveSubjects(principal, allGroups);
            List<GroupView> result = new ArrayList<>();
            for (Group group : allGroups) {
                if (all || own.contains(group)) {
                    result.add(ViewMapper.toView(group));
                }
            }
            return result;
        });
    }

    @Override
    public void addMember(AddMemberCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> {
            guard.require(SecurityAction.GROUP_MEMBER_ADD, rootTarget);
            Group group = requireGroup(command.groupId());
            AbstractUser member = requireSubject(command.memberId());

            accessPolicy.assertNoEscalationForMembership(
                    guard.principal(),
                    group,
                    rootTarget,
                    permissionRepository.findAll(),
                    userRepository.findAllGroups());

            if (subjectHierarchyResolver.wouldCreateCycle(group, member)) {
                throw new DomainInvariantException("Die Mitgliedschaft würde einen Gruppenzyklus erzeugen.");
            }

            group.addMember(member);
            userRepository.save(group);
        });
    }

    @Override
    public void removeMember(RemoveMemberCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> {
            guard.require(SecurityAction.GROUP_MEMBER_REMOVE, rootTarget);
            Group group = requireGroup(command.groupId());
            AbstractUser member = requireSubject(command.memberId());

            accessPolicy.assertNoEscalationForMembership(
                    guard.principal(),
                    group,
                    rootTarget,
                    permissionRepository.findAll(),
                    userRepository.findAllGroups());

            boolean wasMember = group.getMembers().contains(member);
            group.removeMember(member);
            try {
                assertAdministratorRemains();
            } catch (SecurityDomainException e) {
                if (wasMember) {
                    group.addMember(member);
                }
                throw e;
            }
            userRepository.save(group);
        });
    }

    // ---- Rechte und Rollen ----

    @Override
    public RightView createRight(CreateRightCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            guard.require(SecurityAction.RIGHT_CREATE, rootTarget);
            userValidation.validateRightName(command.name());

            String name = command.name().trim();
            rightRepository.findRightByName(name).ifPresent(existing -> {
                throw new DomainInvariantException("Ein Recht mit dem Namen '" + name + "' existiert schon.");
            });

            Right right = new Right(idGenerator.nextRightId().value(), name);
            rightRepository.save(right);
            return ViewMapper.toView(right);
        });
    }

    @Override
    public Optional<RightView> getRight(RightId rightId) {
        Objects.requireNonNull(rightId, "rightId must not be null");
        return read(() -> {
            guard.principal();
            if (!guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
                return Optional.<RightView>empty();
            }
            return rightRepository.findRightById(rightId).map(ViewMapper::toView);
        });
    }

    @Override
    public List<RightView> getRights() {
        return read(() -> {
            List<RightView> result = new ArrayList<>();
            guard.principal();
            if (guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
                for (Right right : rightRepository.findAllRights()) {
                    result.add(ViewMapper.toView(right));
                }
            }
            return result;
        });
    }

    @Override
    public RoleView createRole(CreateRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            guard.require(SecurityAction.ROLE_CREATE, rootTarget);
            userValidation.validateRoleName(command.name());

            String name = command.name().trim();
            rightRepository.findRoleByName(name).ifPresent(existing -> {
                throw new DomainInvariantException("Eine Rolle mit dem Namen '" + name + "' existiert schon.");
            });

            Role role = new Role(idGenerator.nextRoleId().value(), name);
            rightRepository.save(role);
            return ViewMapper.toView(role);
        });
    }

    @Override
    public Optional<RoleView> getRole(RoleId roleId) {
        Objects.requireNonNull(roleId, "roleId must not be null");
        return read(() -> {
            guard.principal();
            if (!guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
                return Optional.<RoleView>empty();
            }
            return rightRepository.findRoleById(roleId).map(ViewMapper::toView);
        });
    }

    @Override
    public List<RoleView> getRoles() {
        return read(() -> {
            List<RoleView> result = new ArrayList<>();
            guard.principal();
            if (guard.isPermitted(SecurityAction.AUTHORITY_READ, rootTarget)) {
                for (Role role : rightRepository.findAllRoles()) {
                    result.add(ViewMapper.toView(role));
                }
            }
            return result;
        });
    }

    @Override
    public Map<String, RoleView> getRolesAsMap() {
        Map<String, RoleView> roles = new LinkedHashMap<>();
        for (RoleView role : getRoles()) {
            roles.put(role.name(), role);
        }
        return roles;
    }

    @Override
    public void addRightToRole(AddRightToRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> {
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
        });
    }

    @Override
    public void removeRightFromRole(RemoveRightFromRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> {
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
        });
    }

    // ---- Berechtigungen ----

    @Override
    public PermissionView grantPermission(GrantPermissionCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            guard.require(SecurityAction.PERMISSION_GRANT, rootTarget);
            AbstractUser subject = requireSubject(command.subjectId());
            AbstractRight authority = requireAuthority(command.authorityId());
            SecuredObjectId target = command.target();

            securedObjectResolver.resolve(target)
                    .orElseThrow(() -> new NotFoundException("SecuredObject", target));

            Optional<Permission> existing = permissionRepository.findByTriple(subject, authority, target);
            if (existing.isPresent()) {
                return ViewMapper.toView(existing.get());
            }

            accessPolicy.assertNoEscalation(
                    guard.principal(),
                    authority,
                    target,
                    rootTarget,
                    permissionRepository.findAll(),
                    userRepository.findAllGroups());

            Permission permission = new Permission(
                    idGenerator.nextPermissionId(),
                    subject,
                    authority,
                    target);
            return ViewMapper.toView(permissionRepository.save(permission));
        });
    }

    @Override
    public void revokePermission(PermissionId permissionId) {
        writeAction(() -> {
            guard.require(SecurityAction.PERMISSION_REVOKE, rootTarget);
            Permission permission = requirePermission(permissionId);
            List<User> allUsers = userRepository.findAllUsers();
            List<Group> allGroups = userRepository.findAllGroups();
            List<Permission> allPermissions = permissionRepository.findAll();
            accessPolicy.assertNoEscalation(
                    guard.principal(),
                    permission.getAuthority(),
                    permission.getTarget(),
                    rootTarget,
                    allPermissions,
                    allGroups);
            administrationPolicy.assertCanRevoke(permission, allUsers, allGroups, allPermissions);
            permissionRepository.delete(permission);
        });
    }

    @Override
    public Optional<PermissionView> getPermission(
            SubjectId subjectId,
            AuthorityId authorityId,
            SecuredObjectId target) {
        return read(() -> {
            requireReadAccessTo(subjectId);
            AbstractUser subject = requireSubject(subjectId);
            AbstractRight authority = requireAuthority(authorityId);
            return permissionRepository.findByTriple(subject, authority, target).map(ViewMapper::toView);
        });
    }

    @Override
    public List<PermissionView> getPermissions(SubjectId subjectId) {
        return read(() -> {
            requireReadAccessTo(subjectId);
            AbstractUser subject = requireSubject(subjectId);
            List<PermissionView> result = new ArrayList<>();
            for (Permission permission : permissionRepository.findBySubject(subject)) {
                result.add(ViewMapper.toView(permission));
            }
            return result;
        });
    }

    @Override
    public List<PermissionView> getEffectivePermissions(SubjectId subjectId) {
        return read(() -> {
            requireReadAccessTo(subjectId);
            AbstractUser subject = requireSubject(subjectId);
            List<Group> allGroups = userRepository.findAllGroups();
            Set<AbstractUser> effectiveSubjects = subjectHierarchyResolver.effectiveSubjects(subject, allGroups);
            List<PermissionView> result = new ArrayList<>();
            for (Permission permission : permissionRepository.findAll()) {
                if (effectiveSubjects.contains(permission.getSubject())) {
                    result.add(ViewMapper.toView(permission));
                }
            }
            return result;
        });
    }

    @Override
    public boolean hasPermission(
            SubjectId subjectId,
            AuthorityId authorityId,
            SecuredObjectId target) {
        return read(() -> {
            requireReadAccessTo(subjectId);
            AbstractUser subject = requireSubject(subjectId);
            AbstractRight authority = requireAuthority(authorityId);
            List<Group> allGroups = userRepository.findAllGroups();
            return authorizationPolicy.isPermitted(
                    subject,
                    authority,
                    target,
                    permissionRepository.findAll(),
                    allGroups);
        });
    }

    @Override
    public List<SecuredObject> getPermittedSecuredObjects(
            SubjectId subjectId,
            AuthorityId authorityId,
            Class<? extends SecuredObject> securedObjectType) {
        Objects.requireNonNull(securedObjectType, "securedObjectType must not be null");
        return read(() -> {
            requireReadAccessTo(subjectId);
            AbstractUser subject = requireSubject(subjectId);
            AbstractRight authority = requireAuthority(authorityId);
            List<Group> allGroups = userRepository.findAllGroups();
            List<Permission> allPermissions = permissionRepository.findAll();

            Map<SecuredObjectId, SecuredObject> permitted = new LinkedHashMap<>();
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
                        .ifPresent(securedObject -> permitted.put(target, securedObject));
            }
            return new ArrayList<>(permitted.values());
        });
    }

    @Override
    public List<UserView> getUsersWithAuthority(AuthorityId authorityId, SecuredObjectId target) {
        return read(() -> {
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
        });
    }

    // ---- Anmeldung (offen) ----

    @Override
    public LoginSession login(LoginCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        Optional<User> found = read(() -> userRepository.findUserByUsername(command.username()));

        // Der Hash wird auch fuer unbekannte Benutzer berechnet, damit die Antwortzeit nichts verraet.
        String storedHash = found.map(User::getPasswordHash).orElseGet(this::dummyHash);
        boolean matches = passwordHasher.matches(command.password(), storedHash);
        if (found.isEmpty() || !matches) {
            audit(command.username(), "LOGIN", AuditEvent.Outcome.FAILURE);
            throw new LoginException();
        }

        User user = found.get();
        if (passwordHasher.needsRehash(storedHash)) {
            write(() -> {
                user.setPasswordHash(passwordHasher.hash(command.password()));
                userRepository.save(user);
                return null;
            });
        }

        LoginSession loginSession = new LoginSession(
                new UserId(user.getId()),
                user.getName(),
                clock.currentTimeMillis());
        session.set(loginSession);
        audit(user.getName(), "LOGIN", AuditEvent.Outcome.SUCCESS);
        return loginSession;
    }

    @Override
    public Optional<LoginSession> currentLogin() {
        return session.get();
    }

    @Override
    public void changeOwnPassword(ChangeOwnPasswordCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> {
            User user = guard.authenticatedUser();
            if (command.oldPassword() == null
                    || !passwordHasher.matches(command.oldPassword(), user.getPasswordHash())) {
                audit(user.getName(), "CHANGE_OWN_PASSWORD", AuditEvent.Outcome.FAILURE);
                throw new ValidationException(Map.of("altesPasswort", "Das alte Passwort ist nicht korrekt."));
            }
            userValidation.validatePassword(command.newPassword());
            if (command.newPassword().equals(command.oldPassword())) {
                throw new ValidationException(Map.of(
                        "passwort", "Das neue Passwort muss sich vom alten unterscheiden."));
            }
            user.changePassword(passwordHasher.hash(command.newPassword()));
            userRepository.save(user);
            audit(user.getName(), "CHANGE_OWN_PASSWORD", AuditEvent.Outcome.SUCCESS);
        });
    }

    @Override
    public void logout() {
        session.clear();
    }

    // ---- Hilfsmethoden ----

    private String dummyHash() {
        String hash = dummyPasswordHash;
        if (hash == null) {
            hash = passwordHasher.hash(UUID.randomUUID().toString());
            dummyPasswordHash = hash;
        }
        return hash;
    }

    private void audit(String principal, String action, AuditEvent.Outcome outcome) {
        audit.record(new AuditEvent(clock.currentTimeMillis(), principal, action, null, outcome));
    }

    private void assertAdministratorRemains() {
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                userRepository.findAllGroups(),
                permissionRepository.findAll());
    }

    /**
     * Eigene Daten sind immer lesbar; fuer andere Subjekte wird {@code PERMISSION_READ} verlangt.
     */
    private void requireReadAccessTo(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        User principal = guard.principal();
        if (subjectId.equals(principal.getSubjectId())) {
            return;
        }
        guard.require(SecurityAction.PERMISSION_READ, rootTarget);
    }

    private static UserId idOf(User user) {
        return new UserId(user.getId());
    }

    private <T> T read(Supplier<T> action) {
        lock.readLock().lock();
        try {
            return action.get();
        } finally {
            lock.readLock().unlock();
        }
    }

    private <T> T write(Supplier<T> action) {
        lock.writeLock().lock();
        try {
            return action.get();
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void writeAction(Runnable action) {
        write(() -> {
            action.run();
            return null;
        });
    }

    private User requireUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return userRepository.findUserById(userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }

    private Group requireGroup(GroupId groupId) {
        Objects.requireNonNull(groupId, "groupId must not be null");
        return userRepository.findGroupById(groupId)
                .orElseThrow(() -> new NotFoundException("Group", groupId));
    }

    private AbstractUser requireSubject(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        return userRepository.findById(subjectId)
                .orElseThrow(() -> new NotFoundException("Subject", subjectId));
    }

    private AbstractRight requireAuthority(AuthorityId authorityId) {
        Objects.requireNonNull(authorityId, "authorityId must not be null");
        return rightRepository.findById(authorityId)
                .orElseThrow(() -> new NotFoundException("Authority", authorityId));
    }

    private Role requireRole(RoleId roleId) {
        Objects.requireNonNull(roleId, "roleId must not be null");
        return rightRepository.findRoleById(roleId)
                .orElseThrow(() -> new NotFoundException("Role", roleId));
    }

    private Permission requirePermission(PermissionId permissionId) {
        Objects.requireNonNull(permissionId, "permissionId must not be null");
        return permissionRepository.findById(permissionId)
                .orElseThrow(() -> new NotFoundException("Permission", permissionId));
    }
}
