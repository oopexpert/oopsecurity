package de.oopexpert.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.adapters.outbound.inmemory.InMemoryPermissionRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryAllowedAuthorities;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryIdGenerator;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryLoginAttemptTracker;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryAuditEventStore;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryRightRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecuredObjectRegistry;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecurityDatabase;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySession;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUnitOfWork;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUserRepository;
import de.oopexpert.security.adapters.outbound.system.SystemClock;
import de.oopexpert.security.adapters.outbound.system.SystemLoggerAudit;
import de.oopexpert.security.application.AccessGuard;
import de.oopexpert.security.application.SecurityApplicationService;
import de.oopexpert.security.application.SecuritySeeder;
import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.AuthorityNotAllowedForTypeException;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.LastAdminDeleteException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.exception.NotAuthenticatedException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.PasswordChangeRequiredException;
import de.oopexpert.security.domain.model.exception.PrivilegeEscalationException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.exception.UserAlreadyExistsException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.RightHierarchyResolver;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.LoginSessionView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.SecuredObjectView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.testsupport.FastPasswordHasher;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * End-to-end tests over the real wiring from {@link SecurityAssembly}.
 * Every test builds its own assembly, so tests are independent of each other.
 */
class SecurityIntegrationTest {

    private static final String INITIAL_PASSWORD = "Initial-Passwort-1";
    private static final String ADMIN_PASSWORD = "Admin-Passwort-123";
    private static final String USER_PASSWORD = "secret-123";
    private static final java.util.Map<SecuredObjectId, SecuredObject> TEST_BUSINESS_OBJECTS =
            new java.util.concurrent.ConcurrentHashMap<>();

    // ---- Anmeldung und Bootstrap ----

    @Test
    void generatedInitialAdminPasswordLetsAdminLogin() {
        SecurityAssembly assembly = SecurityAssembly.create();
        SecurityUseCase useCase = assembly.useCase();
        String initial = assembly.initialAdminPassword().orElseThrow();

        LoginSessionView session = useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, initial));

        assertEquals(SecurityDefaults.ADMIN_USERNAME, session.username());
        assertEquals(session, useCase.currentLogin().orElseThrow());

        useCase.logout();

        assertTrue(useCase.currentLogin().isEmpty());
    }

    @Test
    void configuredInitialPasswordIsUsedAndNotReturnedAgain() {
        SecurityAssembly assembly = fastAssembly();

        assertTrue(assembly.initialAdminPassword().isPresent());
        assertEquals(INITIAL_PASSWORD, assembly.initialAdminPassword().get());
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
    }

    @Test
    void loginWithWrongPasswordFails() {
        SecurityUseCase useCase = fastAssembly().useCase();

        assertThrows(LoginException.class, () -> useCase.login(new LoginCommand(
                SecurityDefaults.ADMIN_USERNAME,
                "wrong")));
        assertThrows(LoginException.class, () -> useCase.login(new LoginCommand("ghost", "wrong")));
        assertTrue(useCase.currentLogin().isEmpty());
    }

    @Test
    void configuredLoginFailuresLockAccountUntilLockoutExpires() {
        SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
                .withInitialAdminPassword(INITIAL_PASSWORD)
                .withPasswordHasher(new FastPasswordHasher())
                .withLoginFailureThreshold(2)
                .withLoginFailureWindow(java.time.Duration.ofSeconds(30))
                .withLoginLockoutDuration(java.time.Duration.ofSeconds(30)));
        SecurityUseCase useCase = assembly.useCase();
        useCase.logout();

        assertThrows(LoginException.class,
                () -> useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "wrong-one")));
        assertThrows(LoginException.class,
                () -> useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "wrong-two")));
        assertThrows(LoginException.class,
                () -> useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD)));
        assertTrue(useCase.currentLogin().isEmpty());
    }

    @Test
    void firstLoginOfSeedAdminRequiresPasswordChange() {
        SecurityUseCase useCase = fastAssembly().useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));

        assertThrows(PasswordChangeRequiredException.class, () -> useCase.getUsers());
        assertThrows(PasswordChangeRequiredException.class,
                () -> useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD)));

        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, ADMIN_PASSWORD));

        assertEquals(1, useCase.getUsers().size());
        useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
    }

    @Test
    void changeOwnPasswordRejectsWrongOldPasswordAndWeakNewPassword() {
        SecurityUseCase useCase = fastAssembly().useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));

        assertThrows(ValidationException.class,
                () -> useCase.changeOwnPassword(new ChangeOwnPasswordCommand("wrong", ADMIN_PASSWORD)));
        assertThrows(ValidationException.class,
                () -> useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, "short")));
        assertThrows(ValidationException.class,
                () -> useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, INITIAL_PASSWORD)));
    }

    @Test
    void changedPasswordReplacesOldPassword() {
        SecurityUseCase useCase = adminAssembly().useCase();
        useCase.logout();

        assertThrows(LoginException.class,
                () -> useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD)));
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, ADMIN_PASSWORD));
    }

    @Test
    void passwordResetByAdministratorRequiresChangeOnNextLogin() {
        SecurityUseCase useCase = adminAssembly().useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));

        useCase.updateUser(new UpdateUserCommand(alice.id(), "alice", "reset-password-1"));
        useCase.login(new LoginCommand("alice", "reset-password-1"));

        assertThrows(PasswordChangeRequiredException.class, () -> useCase.getUsers());
    }

    // ---- Selbstabsicherung ----

    @Test
    void everythingIsRejectedWithoutLogin() {
        SecurityUseCase useCase = fastAssembly().useCase();

        assertThrows(NotAuthenticatedException.class,
                () -> useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD)));
        assertThrows(NotAuthenticatedException.class, () -> useCase.getUsers());
        assertThrows(NotAuthenticatedException.class, () -> useCase.getRoles());
    }

    @Test
    void userWithoutRightsIsDeniedAndSeesOnlyOwnData() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        useCase.createUser(new CreateUserCommand("bob", USER_PASSWORD));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));
        useCase.createGroup(new CreateGroupCommand("other"));

        useCase.login(new LoginCommand("alice", USER_PASSWORD));

        assertThrows(AccessDeniedException.class,
                () -> useCase.createUser(new CreateUserCommand("carol", USER_PASSWORD)));
        assertThrows(AccessDeniedException.class, () -> useCase.createGroup(new CreateGroupCommand("g")));
        assertEquals(List.of(alice), useCase.getUsers());
        assertEquals(List.of("team"), useCase.getGroups().stream().map(GroupView::name).toList());
        assertTrue(useCase.getRoles().isEmpty());
        assertTrue(useCase.getUser(alice.id()).isPresent());
        assertTrue(useCase.getPermissions(alice.subjectId()).isEmpty());
    }

    @Test
    void userMayOnlyCheckPermissionsOfOthersWithPermissionReadRight() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        UserView bob = useCase.createUser(new CreateUserCommand("bob", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        useCase.login(new LoginCommand("alice", USER_PASSWORD));

        assertFalse(useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        assertThrows(AccessDeniedException.class,
                () -> useCase.hasPermission(bob.subjectId(), read.authorityId(), assembly.rootTarget()));
    }

    @Test
    void groupMaintainerCanManageMembershipsAndReadButCannotCreateGroups() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView maintainer = useCase.createUser(new CreateUserCommand("maintainer", USER_PASSWORD));
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RoleView groupMaintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        GroupView other = useCase.createGroup(new CreateGroupCommand("other"));
        grant(useCase, new GrantPermissionCommand(
                maintainer.subjectId(),
                groupMaintainer.authorityId(),
                groupTarget(team)));
        useCase.login(new LoginCommand("maintainer", USER_PASSWORD));

        assertEquals(1, useCase.getGroups().size());
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));
        assertEquals(List.of("maintainer"), useCase.getUsers().stream().map(UserView::name).toList());
        assertTrue(useCase.getGroup(team.id()).orElseThrow().members().contains(alice.subjectId()));
        useCase.removeMember(new RemoveMemberCommand(team.id(), alice.subjectId()));
        assertThrows(AccessDeniedException.class,
                () -> useCase.addMember(new AddMemberCommand(other.id(), alice.subjectId())));

        assertThrows(AccessDeniedException.class,
                () -> useCase.createGroup(new CreateGroupCommand("forbidden")));
        assertThrows(AccessDeniedException.class,
                () -> useCase.createUser(new CreateUserCommand("carol", USER_PASSWORD)));
        assertThrows(AccessDeniedException.class, () -> useCase.createRole(new CreateRoleCommand("Role")));
        assertThrows(AccessDeniedException.class, () -> grant(useCase, new GrantPermissionCommand(
                alice.subjectId(),
                groupMaintainer.authorityId(),
                assembly.rootTarget())));
        assertThrows(AccessDeniedException.class, () -> useCase.deleteUser(alice.id()));
        assertThrows(AccessDeniedException.class,
                () -> useCase.renameGroup(new RenameGroupCommand(team.id(), "renamed")));
        assertThrows(AccessDeniedException.class, () -> useCase.deleteGroup(new DeleteGroupCommand(team.id())));
    }

    @Test
    void deletingGroupSoftDeletesItAndRemovesItsAuthorizationEffects() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        RightView read = useCase.createRight(new CreateRightCommand("GROUP_READ_TEST"));
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));
        grant(useCase, new GrantPermissionCommand(
                team.subjectId(), read.authorityId(), assembly.rootTarget()));
        RoleView groupMaintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        grant(useCase, new GrantPermissionCommand(
                alice.subjectId(), groupMaintainer.authorityId(), groupTarget(team)));

        assertTrue(useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        assertTrue(useCase.hasPermission(alice.subjectId(), groupMaintainer.authorityId(), groupTarget(team)));
        assertTrue(useCase.getGroups().stream().anyMatch(group -> group.id().equals(team.id())));

        useCase.deleteGroup(new DeleteGroupCommand(team.id()));

        assertTrue(useCase.getGroup(team.id()).isEmpty());
        assertTrue(useCase.getGroups().stream().noneMatch(group -> group.id().equals(team.id())));
        assertFalse(useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        assertTrue(useCase.getPermission(alice.subjectId(), groupMaintainer.authorityId(), groupTarget(team)).isEmpty());
        assertThrows(NotFoundException.class, () -> useCase.getPermissions(team.subjectId()));

        GroupView replacement = useCase.createGroup(new CreateGroupCommand("team"));
        assertFalse(replacement.id().equals(team.id()));
    }

    @Test
    void groupDeleteRollsBackGroupPermissionsAndRegistryWhenPermissionDeleteFails() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository users = new InMemoryUserRepository(database);
        InMemoryRightRepository rights = new InMemoryRightRepository(database);
        FailingPermissionRepository permissions = new FailingPermissionRepository(database);
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        InMemoryIdGenerator ids = new InMemoryIdGenerator(database);
        InMemoryAuditEventStore auditEvents = new InMemoryAuditEventStore();
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(database, registry, auditEvents);
        InMemorySession session = new InMemorySession();
        PasswordHasherPort hasher = new FastPasswordHasher();
        SystemClock clock = new SystemClock();
        SystemLoggerAudit audit = new SystemLoggerAudit();
        SubjectHierarchyResolver subjects = new SubjectHierarchyResolver();
        RightHierarchyResolver rightHierarchy = new RightHierarchyResolver();
        AuthorizationPolicy authorization = new AuthorizationPolicy(subjects, rightHierarchy);
        AdministrationPolicy administration = new AdministrationPolicy(
                subjects, rightHierarchy, SecurityDefaults.ADMIN_RIGHT_NAME);
        SecurityAccessPolicy accessPolicy = new SecurityAccessPolicy(authorization, administration);
        SecuritySystem system = new SecuritySystem();
        registry.register(system);
        SecuredObjectId root = system.securedObjectId();
        AccessGuard guard = new AccessGuard(session, users, permissions, accessPolicy, audit, clock);
        SecurityApplicationService service = new SecurityApplicationService(
                users,
                rights,
                permissions,
                new InMemoryAllowedAuthorities(database),
                new de.oopexpert.security.adapters.outbound.inmemory.InMemoryGrantableAuthorities(database),
                registry,
                hasher,
                ids,
                session,
                subjects,
                authorization,
                administration,
                new UserValidation(),
                root,
                guard,
                accessPolicy,
                audit,
                clock,
                unitOfWork,
                new InMemoryLoginAttemptTracker(),
                5,
                java.time.Duration.ofMinutes(15),
                java.time.Duration.ofMinutes(15),
                null);
        SecuritySeeder seeder = new SecuritySeeder(users, rights, permissions, hasher, ids, unitOfWork,
                new InMemoryAllowedAuthorities(database));
        seeder.seed(root, ADMIN_PASSWORD);

        User admin = users.findUserByUsername(SecurityDefaults.ADMIN_USERNAME).orElseThrow();
        admin.changePassword(hasher.hash(ADMIN_PASSWORD));
        session.set(new LoginSession(admin.getSubjectId().asUserId(), admin.getName(), 1L));
        users.save(admin);
        User alice = new User(ids.nextUserId().value(), "alice", hasher.hash(USER_PASSWORD));
        users.save(alice);
        Group team = new Group(ids.nextGroupId().value(), "team");
        registry.register(team);
        users.save(team);
        Right read = new Right(ids.nextRightId().value(), "READ_TEAM");
        rights.save(read);
        Permission teamPermission = new Permission(ids.nextPermissionId(), team, read, team.securedObjectId());
        permissions.save(teamPermission);
        User other = new User(ids.nextUserId().value(), "other", hasher.hash(USER_PASSWORD));
        users.save(other);
        Permission rootPermission = new Permission(ids.nextPermissionId(), other, read, root);
        permissions.save(rootPermission);
        permissions.failNextDelete = true;

        assertThrows(IllegalStateException.class, () -> service.deleteGroup(new DeleteGroupCommand(
                new de.oopexpert.security.domain.model.ids.GroupId(team.getId()))));

        assertFalse(team.isDeleted());
        assertSame(team, users.findGroupById(new de.oopexpert.security.domain.model.ids.GroupId(team.getId()))
                .orElseThrow());
        assertSame(teamPermission, permissions.findById(teamPermission.getId()).orElseThrow());
        assertSame(rootPermission, permissions.findById(rootPermission.getId()).orElseThrow());
        assertSame(team, registry.resolve(team.securedObjectId()).orElseThrow());
        assertTrue(users.findAllGroups().contains(team));
    }

    @Test
    void grantAndRevokePublishSuccessAuditAfterTheirGuardDecision() {
        List<AuditEvent> events = new java.util.ArrayList<>();
        SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD), events::add);
        SecurityUseCase useCase = assembly.useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, ADMIN_PASSWORD));
        UserView subject = useCase.createUser(new CreateUserCommand("audit_subject", USER_PASSWORD));
        RightView authority = useCase.createRight(new CreateRightCommand("AUDIT_READ"));
        useCase.setAllowedAuthorities(new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(
                assembly.rootTarget().typeId(), java.util.Set.of(authority.authorityId())));
        events.clear();

        PermissionView permission = useCase.grantPermission(new GrantPermissionCommand(
                subject.subjectId(), authority.authorityId(), assembly.rootTarget()));
        useCase.revokePermission(permission.id());

        List<AuditEvent> permissionEvents = events.stream()
                .filter(event -> SecurityAction.PERMISSION_GRANT.name().equals(event.action())
                        || SecurityAction.PERMISSION_REVOKE.name().equals(event.action()))
                .toList();
        assertEquals(4, permissionEvents.size());
        assertEquals(AuditEvent.Outcome.ALLOWED, permissionEvents.get(0).outcome());
        assertPermissionSuccess(permissionEvents.get(1), SecurityAction.PERMISSION_GRANT,
                subject.subjectId().value(), subject.name(), authority.authorityId().value(), authority.name(),
                assembly.rootTarget());
        assertEquals(AuditEvent.Outcome.ALLOWED, permissionEvents.get(2).outcome());
        assertPermissionSuccess(permissionEvents.get(3), SecurityAction.PERMISSION_REVOKE,
                subject.subjectId().value(), subject.name(), authority.authorityId().value(), authority.name(),
                assembly.rootTarget());
    }

    private static void assertPermissionSuccess(
            AuditEvent event,
            SecurityAction action,
            long subjectId,
            String subject,
            long authorityId,
            String authority,
            SecuredObjectId target) {
        assertEquals(action.name(), event.action());
        assertEquals(SecurityDefaults.ADMIN_USERNAME, event.principal());
        assertEquals(target.typeId() + "#" + target.id(), event.target());
        assertEquals(AuditEvent.Outcome.SUCCESS, event.outcome());
        assertEquals("subject=USER#" + subjectId + " " + subject + "; authority=RIGHT#" + authorityId + " "
                + authority, event.details());
    }

    @Test
    void renameGroupChangesNameAndAllowsOldNameToBeReused() {
        SecurityUseCase useCase = adminAssembly().useCase();
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));

        GroupView renamed = useCase.renameGroup(new RenameGroupCommand(team.id(), " renamed "));

        assertEquals("renamed", renamed.name());
        assertTrue(useCase.getGroups().stream().noneMatch(group -> group.name().equals("team")));
        assertEquals("team", useCase.createGroup(new CreateGroupCommand("team")).name());
    }

    @Test
    void deletingRightMakesItInactiveWithoutRemovingStoredAssignments() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("READ_SOFT_DELETE"));
        RoleView reader = useCase.createRole(new CreateRoleCommand("ReaderSoftDelete"));
        useCase.addRightToRole(new AddRightToRoleCommand(reader.id(), read.authorityId()));
        grant(useCase, new GrantPermissionCommand(
                alice.subjectId(), reader.authorityId(), assembly.rootTarget()));
        grant(useCase, new GrantPermissionCommand(
                alice.subjectId(), read.authorityId(), assembly.rootTarget()));

        assertTrue(useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        assertTrue(useCase.getRolesAsMap().get(reader.name()).containedRights().contains(read.authorityId()));

        useCase.deleteRight(new DeleteRightCommand(read.id()));

        assertTrue(useCase.getRight(read.id()).isEmpty());
        assertTrue(useCase.getRights().stream().noneMatch(right -> right.id().equals(read.id())));
        assertThrows(NotFoundException.class,
                () -> useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        assertFalse(useCase.getRolesAsMap().get(reader.name()).containedRights().contains(read.authorityId()));
        assertEquals(List.of(reader.authorityId()), useCase.getPermissions(alice.subjectId()).stream()
                .map(PermissionView::authorityId)
                .toList());
        assertEquals("READ_SOFT_DELETE", useCase.createRight(new CreateRightCommand("READ_SOFT_DELETE")).name());
    }

    @Test
    void systemRightCannotBeRenamedOrSoftDeleted() {
        SecurityUseCase useCase = adminAssembly().useCase();
        RightView systemRight = rightNamed(useCase, "SECURITY_ADMIN");

        assertThrows(SystemObjectProtectedException.class,
                () -> useCase.renameRight(new RenameRightCommand(systemRight.id(), "RENAMED_ADMIN")));
        assertThrows(SystemObjectProtectedException.class,
                () -> useCase.deleteRight(new DeleteRightCommand(systemRight.id())));
    }

    @Test
    void renamingRightUpdatesSharedRoleReferenceAndReleasesOriginalName() {
        SecurityUseCase useCase = adminAssembly().useCase();
        RightView read = useCase.createRight(new CreateRightCommand("OLD_READ"));
        RoleView role = useCase.createRole(new CreateRoleCommand("OldReadRole"));
        useCase.addRightToRole(new AddRightToRoleCommand(role.id(), read.authorityId()));

        RightView renamed = useCase.renameRight(new RenameRightCommand(read.id(), " NEW_READ "));

        assertEquals("NEW_READ", renamed.name());
        assertEquals("NEW_READ", useCase.getRight(read.id()).orElseThrow().name());
        assertTrue(useCase.getRights().stream().noneMatch(right -> right.name().equals("OLD_READ")));
        assertEquals("OLD_READ", useCase.createRight(new CreateRightCommand("OLD_READ")).name());
    }

    @Test
    void deletingNestedRoleStopsItsPermissionsButKeepsStoredRoleAndPermissionReferences() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("NESTED_READ"));
        RoleView nested = useCase.createRole(new CreateRoleCommand("NestedReader"));
        RoleView parent = useCase.createRole(new CreateRoleCommand("ParentReader"));
        useCase.addRightToRole(new AddRightToRoleCommand(nested.id(), read.authorityId()));
        useCase.addRightToRole(new AddRightToRoleCommand(parent.id(), nested.authorityId()));
        grant(useCase, new GrantPermissionCommand(
                alice.subjectId(), parent.authorityId(), assembly.rootTarget()));

        assertTrue(useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        useCase.deleteRole(new DeleteRoleCommand(nested.id()));

        assertTrue(useCase.getRole(nested.id()).isEmpty());
        assertFalse(useCase.hasPermission(alice.subjectId(), read.authorityId(), assembly.rootTarget()));
        assertFalse(useCase.getRole(parent.id()).orElseThrow().containedRights().contains(nested.authorityId()));
        assertEquals(1, useCase.getPermissions(alice.subjectId()).size());
        assertEquals("NestedReader", useCase.createRole(new CreateRoleCommand("NestedReader")).name());
    }

    @Test
    void systemRolesCannotBeRenamedOrSoftDeleted() {
        SecurityUseCase useCase = adminAssembly().useCase();
        RoleView admin = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        RoleView maintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);

        for (RoleView systemRole : List.of(admin, maintainer)) {
            assertThrows(SystemObjectProtectedException.class,
                    () -> useCase.renameRole(new RenameRoleCommand(systemRole.id(), "RenamedSystemRole")));
            assertThrows(SystemObjectProtectedException.class,
                    () -> useCase.deleteRole(new DeleteRoleCommand(systemRole.id())));
        }
    }

    @Test
    void renamedRoleKeepsItsPermissionAssignmentsAndReleasesOldName() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RoleView role = useCase.createRole(new CreateRoleCommand("OriginalRole"));
        grant(useCase, new GrantPermissionCommand(
                alice.subjectId(), role.authorityId(), assembly.rootTarget()));

        RoleView renamed = useCase.renameRole(new RenameRoleCommand(role.id(), " RenamedRole "));

        assertEquals("RenamedRole", renamed.name());
        assertTrue(useCase.getPermissions(alice.subjectId()).stream()
                .anyMatch(permission -> permission.authorityId().equals(role.authorityId())));
        assertEquals("OriginalRole", useCase.createRole(new CreateRoleCommand("OriginalRole")).name());
    }

    @Test
    void administratorRoleComposesGroupMaintainerAndAllActionRights() {
        SecurityUseCase useCase = adminAssembly().useCase();
        RoleView admin = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        RoleView groupMaintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);

        assertTrue(admin.containedRights().contains(groupMaintainer.authorityId()));
        List<String> rightNames = useCase.getRights().stream().map(RightView::name).toList();
        for (SecurityAction action : SecurityAction.values()) {
            assertTrue(rightNames.contains(action.rightName()), action.rightName());
        }
        for (SecurityAction action : List.of(SecurityAction.GRANTABLE_AUTHORITIES_READ,
                SecurityAction.GRANTABLE_AUTHORITIES_SET, SecurityAction.GRANTABLE_AUTHORITIES_CLEAR)) {
            assertTrue(admin.containedRights().contains(rightNamed(useCase, action.rightName()).authorityId()),
                    action.rightName());
        }
        assertTrue(rightNames.contains(SecurityDefaults.ADMIN_RIGHT_NAME));
    }

    @Test
    void registeredSecuredObjectCanReceivePermissionAndUnregisterRemovesPermission() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        TestSecuredObject object = new TestSecuredObject(701);
        TEST_BUSINESS_OBJECTS.put(SecuredObjectId.of(object), object);
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object));

        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("OBJECT_READ"));
        SecuredObjectId objectId = SecuredObjectId.of(object);
        grant(useCase, new GrantPermissionCommand(alice.subjectId(), read.authorityId(), objectId));

        assertTrue(useCase.hasPermission(alice.subjectId(), read.authorityId(), objectId));
        assertEquals(List.of(new SecuredObjectView(objectId)), useCase.getPermittedSecuredObjects(
                alice.subjectId(), read.authorityId(), TestSecuredObject.class));

        useCase.unregisterSecuredObject(new UnregisterSecuredObjectCommand(objectId));

        assertFalse(useCase.hasPermission(alice.subjectId(), read.authorityId(), objectId));
        assertTrue(useCase.getPermission(alice.subjectId(), read.authorityId(), objectId).isEmpty());
        assertTrue(useCase.getPermittedSecuredObjects(
                alice.subjectId(), read.authorityId(), TestSecuredObject.class).isEmpty());
    }

    @Test
    void consumerBusinessResolverSuppliesCanonicalObjectAfterAssemblyRestart() {
        TestSecuredObject object = new TestSecuredObject(710);
        var objectId = SecuredObjectId.of(object);
        BusinessObjectResolverPort resolver = requested -> objectId.equals(requested)
                ? java.util.Optional.of(object)
                : java.util.Optional.empty();
        SecurityAssembly assembly = adminAssembly(resolver);
        SecurityUseCase useCase = assembly.useCase();
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object));

        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("OBJECT_READ_RESTART"));
        grant(useCase, new GrantPermissionCommand(alice.subjectId(), read.authorityId(), objectId));
        assertEquals(List.of(new SecuredObjectView(objectId)), useCase.getPermittedSecuredObjects(
                alice.subjectId(), read.authorityId(), TestSecuredObject.class));

        SecurityAssembly restarted = adminAssembly(resolver);
        SecurityUseCase restartedUseCase = restarted.useCase();
        UserView restartedAlice = restartedUseCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView restartedRead = restartedUseCase.createRight(new CreateRightCommand("OBJECT_READ_RESTART"));
        restartedUseCase.registerSecuredObject(new RegisterSecuredObjectCommand(new TestSecuredObject(710)));
        grant(restartedUseCase, new GrantPermissionCommand(
                restartedAlice.subjectId(), restartedRead.authorityId(), objectId));
        assertEquals(List.of(new SecuredObjectView(objectId)), restartedUseCase.getPermittedSecuredObjects(
                restartedAlice.subjectId(), restartedRead.authorityId(), TestSecuredObject.class));
    }

    @Test
    void unregisteringBusinessTargetDoesNotUnregisterConsumerBusinessObject() {
        TestSecuredObject object = new TestSecuredObject(711);
        var objectId = SecuredObjectId.of(object);
        BusinessObjectResolverPort resolver = requested -> objectId.equals(requested)
                ? java.util.Optional.of(object)
                : java.util.Optional.empty();
        SecurityUseCase useCase = adminAssembly(resolver).useCase();
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object));
        useCase.unregisterSecuredObject(new UnregisterSecuredObjectCommand(objectId));

        assertTrue(resolver.resolve(objectId).isPresent());
    }

    @Test
    void groupMaintainerCannotRegisterOrUnregisterSecuredObjects() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView maintainer = useCase.createUser(new CreateUserCommand("maintainer", USER_PASSWORD));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        RoleView groupMaintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        grant(useCase, new GrantPermissionCommand(
                maintainer.subjectId(), groupMaintainer.authorityId(), groupTarget(team)));
        TestSecuredObject object = new TestSecuredObject(702);
        TEST_BUSINESS_OBJECTS.put(SecuredObjectId.of(object), object);
        useCase.login(new LoginCommand("maintainer", USER_PASSWORD));

        assertThrows(AccessDeniedException.class,
                () -> useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object)));

        useCase.logout();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, ADMIN_PASSWORD));
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object));
        useCase.logout();
        useCase.login(new LoginCommand("maintainer", USER_PASSWORD));
        assertThrows(AccessDeniedException.class,
                () -> useCase.unregisterSecuredObject(new UnregisterSecuredObjectCommand(SecuredObjectId.of(object))));
        assertTrue(useCase.getGroup(team.id()).isPresent());
    }

    @Test
    void registeredSecuredObjectIdCannotReplaceExistingObject() {
        SecurityUseCase useCase = adminAssembly().useCase();
        TestSecuredObject first = new TestSecuredObject(703);
        TestSecuredObject duplicate = new TestSecuredObject(703);
        TEST_BUSINESS_OBJECTS.put(SecuredObjectId.of(first), first);
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(first));

        assertThrows(de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException.class,
                () -> useCase.registerSecuredObject(new RegisterSecuredObjectCommand(duplicate)));
    }

    @Test
    void securedObjectRemovalCannotRemoveSecuritySystemRoot() {
        SecurityAssembly assembly = adminAssembly();

        assertThrows(SystemObjectProtectedException.class,
                () -> assembly.useCase().unregisterSecuredObject(
                        new UnregisterSecuredObjectCommand(assembly.rootTarget())));
    }

    @Test
    void delegatedGranterCannotEscalateBeyondOwnRights() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView carol = useCase.createUser(new CreateUserCommand("carol", USER_PASSWORD));
        UserView dave = useCase.createUser(new CreateUserCommand("dave", USER_PASSWORD));
        RightView grantRight = rightNamed(useCase, SecurityAction.PERMISSION_GRANT.rightName());
        RoleView admin = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        RoleView granter = useCase.createRole(new CreateRoleCommand("Granter"));
        useCase.addRightToRole(new AddRightToRoleCommand(granter.id(), grantRight.authorityId()));
        grant(useCase, new GrantPermissionCommand(carol.subjectId(), granter.authorityId(), root));
        useCase.setAllowedAuthorities(new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(
                root.typeId(), java.util.Set.of(granter.authorityId(), admin.authorityId(), grantRight.authorityId())));

        useCase.login(new LoginCommand("carol", USER_PASSWORD));

        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(carol.subjectId(), admin.authorityId(), root)));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(dave.subjectId(), admin.authorityId(), root)));
        PermissionView granted = useCase.grantPermission(
                new GrantPermissionCommand(dave.subjectId(), grantRight.authorityId(), root));
        assertEquals(dave.subjectId(), granted.subjectId());
    }

    @Test
    void groupMaintainerCannotAddMembersToGroupsWithForeignPermissions() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView maintainer = useCase.createUser(new CreateUserCommand("maintainer", USER_PASSWORD));
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RoleView admin = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        RoleView groupMaintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        GroupView admins = useCase.createGroup(new CreateGroupCommand("admins"));
        GroupView harmless = useCase.createGroup(new CreateGroupCommand("harmless"));
        GroupView outsider = useCase.createGroup(new CreateGroupCommand("outsider"));
        grant(useCase, new GrantPermissionCommand(admins.subjectId(), admin.authorityId(), root));
        grant(useCase, new GrantPermissionCommand(
                maintainer.subjectId(),
                groupMaintainer.authorityId(),
                groupTarget(harmless)));
        grant(useCase, new GrantPermissionCommand(
                maintainer.subjectId(), groupMaintainer.authorityId(), groupTarget(admins)));
        useCase.login(new LoginCommand("maintainer", USER_PASSWORD));

        assertThrows(PrivilegeEscalationException.class,
                () -> useCase.addMember(new AddMemberCommand(admins.id(), alice.subjectId())));
        useCase.addMember(new AddMemberCommand(harmless.id(), alice.subjectId()));
        assertThrows(PrivilegeEscalationException.class,
                () -> useCase.removeMember(new RemoveMemberCommand(admins.id(), maintainer.subjectId())));
        assertThrows(AccessDeniedException.class,
                () -> useCase.addMember(new AddMemberCommand(outsider.id(), alice.subjectId())));
    }

    @Test
    void systemObjectsAreProtected() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView admin = userNamed(useCase, SecurityDefaults.ADMIN_USERNAME);
        RoleView adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        RightView read = useCase.createRight(new CreateRightCommand("READ"));

        assertThrows(SystemObjectProtectedException.class, () -> useCase.deleteUser(admin.id()));
        assertThrows(SystemObjectProtectedException.class,
                () -> useCase.updateUser(new UpdateUserCommand(admin.id(), "renamed", null)));
        assertThrows(SystemObjectProtectedException.class,
                () -> useCase.addRightToRole(new AddRightToRoleCommand(adminRole.id(), read.authorityId())));
        assertThrows(SystemObjectProtectedException.class, () -> useCase.removeRightFromRole(
                new RemoveRightFromRoleCommand(adminRole.id(), rightNamed(useCase, "SECURITY_ADMIN").authorityId())));
        assertThrows(DomainInvariantException.class,
                () -> useCase.createRole(new CreateRoleCommand(SecurityDefaults.ADMIN_ROLE_NAME)));
    }

    // ---- Letzter Administrator ----

    @Test
    void seedAdministratorCannotBeDeleted() {
        SecurityUseCase useCase = adminAssembly().useCase();
        UserView admin = userNamed(useCase, SecurityDefaults.ADMIN_USERNAME);

        assertThrows(SystemObjectProtectedException.class, () -> useCase.deleteUser(admin.id()));
    }

    @Test
    void lastAdministratorCannotBeDeletedEvenWhenNotTheSeedAdmin() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = makeAdministrator(assembly, "alice");
        revokeSeedAdminPermission(useCase, assembly);
        useCase.login(new LoginCommand("alice", USER_PASSWORD));

        assertThrows(LastAdminDeleteException.class, () -> useCase.deleteUser(alice.id()));
    }

    @Test
    void lastAdministratorRightCannotBeRevoked() {
        SecurityUseCase useCase = adminAssembly().useCase();
        UserView admin = userNamed(useCase, SecurityDefaults.ADMIN_USERNAME);
        AuthorityId adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME).authorityId();
        PermissionView adminPermission = useCase.getPermissions(admin.subjectId()).stream()
                .filter(permission -> permission.authorityId().equals(adminRole))
                .findFirst()
                .orElseThrow();

        assertThrows(LastAdminRightRevokeException.class,
                () -> useCase.revokePermission(adminPermission.id()));
    }

    @Test
    void lastAdministratorCannotLoseAdminRightByLeavingAGroup() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        RoleView adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        GroupView ops = useCase.createGroup(new CreateGroupCommand("ops"));
        grant(useCase, new GrantPermissionCommand(ops.subjectId(), adminRole.authorityId(), assembly.rootTarget()));
        useCase.addMember(new AddMemberCommand(ops.id(), alice.subjectId()));
        revokeSeedAdminPermission(useCase, assembly);
        useCase.login(new LoginCommand("alice", USER_PASSWORD));

        assertThrows(LastAdminRightRevokeException.class,
                () -> useCase.removeMember(new RemoveMemberCommand(ops.id(), alice.subjectId())));

        assertTrue(useCase.getGroup(ops.id()).orElseThrow().members().contains(alice.subjectId()));
    }

    @Test
    void lastAdministratorCannotLoseAdminRightByRoleChange() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        RoleView adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RoleView boss = useCase.createRole(new CreateRoleCommand("Boss"));
        useCase.addRightToRole(new AddRightToRoleCommand(boss.id(), adminRole.authorityId()));
        grant(useCase, new GrantPermissionCommand(alice.subjectId(), boss.authorityId(), assembly.rootTarget()));
        revokeSeedAdminPermission(useCase, assembly);
        useCase.login(new LoginCommand("alice", USER_PASSWORD));

        assertThrows(LastAdminRightRevokeException.class, () -> useCase.removeRightFromRole(
                new RemoveRightFromRoleCommand(boss.id(), adminRole.authorityId())));

        assertTrue(useCase.getRole(boss.id()).orElseThrow().containedRights().contains(adminRole.authorityId()));
    }

    // ---- Konsumenten-Funktionen ----

    @Test
    void duplicateUsernameIsRejected() {
        SecurityUseCase useCase = adminAssembly().useCase();
        useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));

        assertThrows(UserAlreadyExistsException.class,
                () -> useCase.createUser(new CreateUserCommand("alice", "secret-456")));
    }

    @Test
    void groupPermissionIsInheritedByMember() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        RoleView reader = useCase.createRole(new CreateRoleCommand("Reader"));
        useCase.addRightToRole(new AddRightToRoleCommand(reader.id(), read.authorityId()));

        grant(useCase, new GrantPermissionCommand(team.subjectId(), reader.authorityId(), root));

        assertTrue(useCase.hasPermission(alice.subjectId(), read.authorityId(), root));
        assertTrue(useCase.hasPermission(team.subjectId(), reader.authorityId(), root));
        assertTrue(useCase.getUsersWithAuthority(read.authorityId(), root).contains(alice));
    }

    @Test
    void nonMemberDoesNotInheritGroupPermission() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView bob = useCase.createUser(new CreateUserCommand("bob", USER_PASSWORD));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        grant(useCase, new GrantPermissionCommand(team.subjectId(), read.authorityId(), root));

        assertFalse(useCase.hasPermission(bob.subjectId(), read.authorityId(), root));
    }

    @Test
    void permittedSecuredObjectsContainRootForPermittedUser() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        grant(useCase, new GrantPermissionCommand(alice.subjectId(), read.authorityId(), root));

        List<SecuredObjectView> permitted = useCase.getPermittedSecuredObjects(
                alice.subjectId(),
                read.authorityId(),
                SecuritySystem.class);

        assertEquals(1, permitted.size());
        assertEquals(root, permitted.get(0).id());
    }

    @Test
    void grantingTheSamePermissionTwiceIsIdempotent() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        GrantPermissionCommand command = new GrantPermissionCommand(team.subjectId(), read.authorityId(), root);

        PermissionView first = grant(useCase, command);
        PermissionView second = grant(useCase, command);

        assertEquals(first.id(), second.id());
    }

    @Test
    void nestedGroupsAreEvaluated() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        GroupView organisation = useCase.createGroup(new CreateGroupCommand("organisation"));
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));
        useCase.addMember(new AddMemberCommand(organisation.id(), team.subjectId()));
        RightView readAll = useCase.createRight(new CreateRightCommand("READ_ALL"));
        grant(useCase, new GrantPermissionCommand(organisation.subjectId(), readAll.authorityId(), root));

        assertTrue(useCase.hasPermission(alice.subjectId(), readAll.authorityId(), root));
    }

    @Test
    void groupCycleIsRejected() {
        SecurityUseCase useCase = adminAssembly().useCase();
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        GroupView organisation = useCase.createGroup(new CreateGroupCommand("organisation"));
        useCase.addMember(new AddMemberCommand(organisation.id(), team.subjectId()));

        assertThrows(DomainInvariantException.class,
                () -> useCase.addMember(new AddMemberCommand(team.id(), organisation.subjectId())));
    }

    @Test
    void nestedRolesAreEvaluated() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView write = useCase.createRight(new CreateRightCommand("WRITE"));
        RoleView writer = useCase.createRole(new CreateRoleCommand("Writer"));
        RoleView superWriter = useCase.createRole(new CreateRoleCommand("SuperWriter"));
        useCase.addRightToRole(new AddRightToRoleCommand(writer.id(), write.authorityId()));
        useCase.addRightToRole(new AddRightToRoleCommand(superWriter.id(), writer.authorityId()));
        grant(useCase, new GrantPermissionCommand(alice.subjectId(), superWriter.authorityId(), root));

        assertTrue(useCase.hasPermission(alice.subjectId(), write.authorityId(), root));
    }

    @Test
    void roleCycleIsRejected() {
        SecurityUseCase useCase = adminAssembly().useCase();
        RoleView writer = useCase.createRole(new CreateRoleCommand("Writer"));
        RoleView superWriter = useCase.createRole(new CreateRoleCommand("SuperWriter"));
        useCase.addRightToRole(new AddRightToRoleCommand(superWriter.id(), writer.authorityId()));

        assertThrows(DomainInvariantException.class,
                () -> useCase.addRightToRole(new AddRightToRoleCommand(writer.id(), superWriter.authorityId())));
    }

    @Test
    void deletedUserIsGone() {
        SecurityUseCase useCase = adminAssembly().useCase();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        assertTrue(useCase.getUser(alice.id()).isPresent());

        useCase.deleteUser(alice.id());

        assertTrue(useCase.getUser(alice.id()).isEmpty());
    }

    @Test
    void sessionOfDeletedUserIsNoLongerValid() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView alice = makeAdministrator(assembly, "alice");
        useCase.login(new LoginCommand("alice", USER_PASSWORD));
        useCase.deleteUser(alice.id());

        assertThrows(NotAuthenticatedException.class, () -> useCase.getUsers());
    }

    // ---- Zielbezogenes Vergeben und Entziehen (Maria = Manager@C1, Walter = Wurzelrecht, Admin, Anonym) ----

    @Test
    void managerGrantsAndRevokesInspectorOnOwnClient() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        login(useCase, "maria");

        PermissionView granted = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));

        assertEquals(f.u1().subjectId(), granted.subjectId());
        assertEquals(f.inspector().authorityId(), granted.authorityId());
        assertEquals(f.c1(), granted.target());
        loginAdmin(useCase);
        assertTrue(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));

        login(useCase, "maria");
        useCase.revokePermission(granted.id());

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
    }

    @Test
    void managerCanGrantViaGroupMembershipAndRepeatedGrantIsIdempotent() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        UserView nina = useCase.createUser(new CreateUserCommand("nina", USER_PASSWORD));
        GroupView managers = useCase.createGroup(new CreateGroupCommand("managers"));
        useCase.addMember(new AddMemberCommand(managers.id(), nina.subjectId()));
        grant(useCase, new GrantPermissionCommand(managers.subjectId(), f.manager().authorityId(), f.c1()));
        long grantEventsBefore = countPermissionAuditEvents(f.auditEvents(), SecurityAction.PERMISSION_GRANT);
        login(useCase, "nina");

        PermissionView first = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        PermissionView second = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));

        assertEquals(first.id(), second.id());
        assertEquals(grantEventsBefore + 1,
                countPermissionAuditEvents(f.auditEvents(), SecurityAction.PERMISSION_GRANT));
        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2())));
    }

    @Test
    void managerCannotGrantOrRevokeOnForeignClient() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of(f.inspector().authorityId())));
        PermissionView foreign = grant(useCase,
                new GrantPermissionCommand(f.u2().subjectId(), f.inspector().authorityId(), f.c2()));
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2())));
        assertThrows(AccessDeniedException.class, () -> useCase.revokePermission(foreign.id()));

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c2()));
        assertTrue(useCase.hasPermission(f.u2().subjectId(), f.inspector().authorityId(), f.c2()));
    }

    @Test
    void managerRightOnClientDoesNotExtendToOtherObjectsOfTheSameType() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1Inspection())));

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1Inspection()));
    }

    @Test
    void managerCannotGrantOrRevokeOnRoot() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        PermissionView rootPermission = grant(useCase,
                new GrantPermissionCommand(f.u2().subjectId(), f.observer().authorityId(), f.root()));
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.observer().authorityId(), f.root())));
        assertThrows(AccessDeniedException.class, () -> useCase.revokePermission(rootPermission.id()));

        loginAdmin(useCase);
        assertTrue(useCase.hasPermission(f.u2().subjectId(), f.observer().authorityId(), f.root()));
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.observer().authorityId(), f.root()));
    }

    @Test
    void managerCannotGrantAdministratorRoleOnOwnClient() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        AuthorityId administrator = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME).authorityId();
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of(f.inspector().authorityId())));
        login(useCase, "maria");

        assertThrows(AuthorityNotAllowedForTypeException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.maria().subjectId(), administrator, f.c1())));

        loginAdmin(useCase);
        allowForType(useCase, f.c1().typeId(), administrator);
        login(useCase, "maria");

        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.maria().subjectId(), administrator, f.c1())));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), administrator, f.c1())));

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.maria().subjectId(), administrator, f.c1()));
        assertFalse(useCase.hasPermission(f.u1().subjectId(), administrator, f.c1()));
    }

    @Test
    void managerCannotGrantRoleWithRightOutsideOwnRightsNorConfirmExistingGrantOfIt() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        RoleView special = specialRole(useCase);
        PermissionView existing = grant(useCase,
                new GrantPermissionCommand(f.u1().subjectId(), special.authorityId(), f.c1()));
        login(useCase, "maria");

        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u2().subjectId(), special.authorityId(), f.c1())));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), special.authorityId(), f.c1())));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.revokePermission(existing.id()));

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.u2().subjectId(), special.authorityId(), f.c1()));
        assertTrue(useCase.hasPermission(f.u1().subjectId(), special.authorityId(), f.c1()));
    }

    @Test
    void managerRepeatedGrantOfForeignClientPermissionIsDeniedInsteadOfReturningIt() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        grant(useCase, new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2()));
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2())));
    }

    @Test
    void managerGetsAccessDeniedForUnregisteredClientWhereWalterGetsNotFound() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c9())));

        login(useCase, "walter");

        assertThrows(NotFoundException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c9())));
    }

    @Test
    void managerGetsAccessDeniedForUnknownPermissionWhereWalterGetsNotFound() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        PermissionId unknown = new PermissionId(99_999);
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.revokePermission(unknown));

        login(useCase, "walter");

        assertThrows(NotFoundException.class, () -> useCase.revokePermission(unknown));
    }

    @Test
    void managerGetsNotFoundForUnknownSubjectOrAuthorityOnOwnClient() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        UserView ghost = useCase.createUser(new CreateUserCommand("ghost", USER_PASSWORD));
        useCase.deleteUser(ghost.id());
        RightView obsolete = useCase.createRight(new CreateRightCommand("OBSOLETE"));
        useCase.deleteRight(new DeleteRightCommand(obsolete.id()));
        login(useCase, "maria");

        assertThrows(NotFoundException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(ghost.subjectId(), f.inspector().authorityId(), f.c1())));
        assertThrows(NotFoundException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), obsolete.authorityId(), f.c1())));
    }

    @Test
    void walterKeepsRootRightBehaviorOfVersion100() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        RoleView special = specialRole(useCase);
        PermissionView existing = grant(useCase,
                new GrantPermissionCommand(f.u2().subjectId(), special.authorityId(), f.c1()));
        login(useCase, "walter");

        PermissionView onC1 = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        PermissionView onC2 = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2()));
        PermissionView onRoot = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.observer().authorityId(), f.root()));

        assertEquals(f.c1(), onC1.target());
        assertEquals(f.c2(), onC2.target());
        assertEquals(f.root(), onRoot.target());
        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), special.authorityId(), f.c1())));
        assertEquals(existing.id(), useCase.grantPermission(
                new GrantPermissionCommand(f.u2().subjectId(), special.authorityId(), f.c1())).id());

        useCase.revokePermission(onC1.id());
        useCase.revokePermission(onC2.id());
        useCase.revokePermission(onRoot.id());

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c2()));
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.observer().authorityId(), f.root()));
    }

    @Test
    void walterStillCannotRevokeTheAdministratorPermissionBecauseOfEscalationCheck() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        PermissionView adminPermission = administratorPermissionOfSeedAdmin(useCase);
        login(useCase, "walter");

        assertThrows(PrivilegeEscalationException.class, () -> useCase.revokePermission(adminPermission.id()));
    }

    @Test
    void administratorGrantsWithoutEscalationCheckAndKeepsLastAdministratorProtection() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        RoleView special = specialRole(useCase);
        PermissionView granted = grant(useCase,
                new GrantPermissionCommand(f.u1().subjectId(), special.authorityId(), f.c1()));
        PermissionView again = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), special.authorityId(), f.c1()));
        PermissionView adminPermission = administratorPermissionOfSeedAdmin(useCase);

        assertEquals(granted.id(), again.id());
        assertThrows(LastAdminRightRevokeException.class, () -> useCase.revokePermission(adminPermission.id()));
        useCase.revokePermission(granted.id());
        assertFalse(useCase.hasPermission(f.u1().subjectId(), special.authorityId(), f.c1()));
    }

    @Test
    void anonymousCallerIsRejectedBeforeAnyLookup() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        PermissionView permission = grant(useCase,
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        useCase.logout();

        assertThrows(NotAuthenticatedException.class,
                () -> useCase.grantPermission(new GrantPermissionCommand(null, null, null)));
        assertThrows(NotAuthenticatedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c9())));
        assertThrows(NotAuthenticatedException.class, () -> useCase.revokePermission(null));
        assertThrows(NotAuthenticatedException.class, () -> useCase.revokePermission(new PermissionId(99_999)));
        assertThrows(NotAuthenticatedException.class, () -> useCase.revokePermission(permission.id()));

        loginAdmin(useCase);
        assertTrue(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
    }

    @Test
    void pendingPasswordChangeIsReportedBeforeAnyLookup() {
        SecurityAssembly assembly = fastAssembly();
        SecurityUseCase useCase = assembly.useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));

        assertThrows(PasswordChangeRequiredException.class,
                () -> useCase.grantPermission(new GrantPermissionCommand(null, null, null)));
        assertThrows(PasswordChangeRequiredException.class, () -> useCase.revokePermission(new PermissionId(1)));
    }

    @Test
    void removingTheClientOrTheManagerRemovesPermissionsAndEndsDelegation() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        PermissionView inspection = grant(useCase,
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        UserView otherManager = useCase.createUser(new CreateUserCommand("manuel", USER_PASSWORD));
        PermissionView otherManagerPermission = grant(useCase,
                new GrantPermissionCommand(otherManager.subjectId(), f.manager().authorityId(), f.c1()));

        useCase.deleteUser(otherManager.id());

        login(useCase, "walter");
        assertThrows(NotFoundException.class, () -> useCase.revokePermission(otherManagerPermission.id()));

        loginAdmin(useCase);
        useCase.unregisterSecuredObject(new UnregisterSecuredObjectCommand(f.c1()));

        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        assertFalse(useCase.hasPermission(f.maria().subjectId(), f.manager().authorityId(), f.c1()));
        login(useCase, "maria");
        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u2().subjectId(), f.inspector().authorityId(), f.c1())));
        assertThrows(AccessDeniedException.class, () -> useCase.revokePermission(inspection.id()));
    }

    // ---- Hilfsmethoden ----

    /**
     * Testfigur der zielbezogenen Delegation: Maria = Manager@C1, Walter = Grant/Revoke nur auf der Wurzel
     * (plus Inspector auf C1/C2, damit seine Eskalationspruefung greifen kann). Angemeldet ist der Administrator.
     */
    private record DelegationFixture(
            SecurityAssembly assembly,
            SecurityUseCase useCase,
            InMemoryAuditEventStore auditEvents,
            SecuredObjectId root,
            SecuredObjectId c1,
            SecuredObjectId c2,
            SecuredObjectId c1Inspection,
            SecuredObjectId c9,
            RoleView manager,
            RoleView inspector,
            RoleView observer,
            UserView maria,
            UserView walter,
            UserView u1,
            UserView u2) {
    }

    private static DelegationFixture delegationFixture() {
        InMemoryAuditEventStore auditEvents = new InMemoryAuditEventStore();
        SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD)
                .withBusinessObjectResolver(id -> java.util.Optional.ofNullable(TEST_BUSINESS_OBJECTS.get(id))),
                auditEvents);
        SecurityUseCase useCase = assembly.useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, ADMIN_PASSWORD));
        SecuredObjectId c1 = registerTestObject(useCase, 9101);
        SecuredObjectId c2 = registerTestObject(useCase, 9102);
        SecuredObjectId c1Inspection = registerTestObject(useCase, 9103);
        SecuredObjectId c9 = SecuredObjectId.of(new TestSecuredObject(9199));
        RightView inspect = useCase.createRight(new CreateRightCommand("INSPECT"));
        RightView grantRight = rightNamed(useCase, SecurityAction.PERMISSION_GRANT.rightName());
        RightView revokeRight = rightNamed(useCase, SecurityAction.PERMISSION_REVOKE.rightName());
        RightView readRight = rightNamed(useCase, SecurityAction.PERMISSION_READ.rightName());
        RoleView inspector = useCase.createRole(new CreateRoleCommand("Inspector"));
        useCase.addRightToRole(new AddRightToRoleCommand(inspector.id(), inspect.authorityId()));
        RoleView manager = useCase.createRole(new CreateRoleCommand("Manager"));
        useCase.addRightToRole(new AddRightToRoleCommand(manager.id(), grantRight.authorityId()));
        useCase.addRightToRole(new AddRightToRoleCommand(manager.id(), revokeRight.authorityId()));
        useCase.addRightToRole(new AddRightToRoleCommand(manager.id(), inspect.authorityId()));
        RoleView delegator = useCase.createRole(new CreateRoleCommand("Delegator"));
        useCase.addRightToRole(new AddRightToRoleCommand(delegator.id(), grantRight.authorityId()));
        useCase.addRightToRole(new AddRightToRoleCommand(delegator.id(), revokeRight.authorityId()));
        RoleView observer = useCase.createRole(new CreateRoleCommand("Observer"));
        UserView maria = useCase.createUser(new CreateUserCommand("maria", USER_PASSWORD));
        UserView walter = useCase.createUser(new CreateUserCommand("walter", USER_PASSWORD));
        UserView u1 = useCase.createUser(new CreateUserCommand("u1", USER_PASSWORD));
        UserView u2 = useCase.createUser(new CreateUserCommand("u2", USER_PASSWORD));
        SecuredObjectId root = assembly.rootTarget();
        allowForType(useCase, c1.typeId(), manager.authorityId());
        allowForType(useCase, c1.typeId(), inspector.authorityId());
        allowForType(useCase, c2.typeId(), inspector.authorityId());
        grant(useCase, new GrantPermissionCommand(maria.subjectId(), manager.authorityId(), c1));
        grant(useCase, new GrantPermissionCommand(walter.subjectId(), delegator.authorityId(), root));
        grant(useCase, new GrantPermissionCommand(walter.subjectId(), inspector.authorityId(), c1));
        grant(useCase, new GrantPermissionCommand(walter.subjectId(), inspector.authorityId(), c2));
        allowForType(useCase, root.typeId(), observer.authorityId());
        return new DelegationFixture(assembly, useCase, auditEvents, root, c1, c2, c1Inspection, c9,
                manager, inspector, observer, maria, walter, u1, u2);
    }

    @Test
    void targetScopedReadsAreLimitedToTheManagersClientAndHideUnknownSubjects() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        PermissionView clientOnePermission = grant(useCase,
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        grant(useCase, new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2()));
        grant(useCase, new GrantPermissionCommand(f.u1().subjectId(), f.observer().authorityId(), f.root()));
        GroupView readers = useCase.createGroup(new CreateGroupCommand("client-one-readers"));
        useCase.addMember(new AddMemberCommand(readers.id(), f.maria().subjectId()));
        RightView readRight = rightNamed(useCase, SecurityAction.PERMISSION_READ.rightName());
        grant(useCase, new GrantPermissionCommand(readers.subjectId(), readRight.authorityId(), f.c1()));
        login(useCase, "maria");

        assertTrue(useCase.getUsersWithAuthority(f.inspector().authorityId(), f.c1()).contains(f.u1()));
        assertFalse(useCase.getUsersWithAuthority(f.inspector().authorityId(), f.c1()).contains(f.u2()));
        assertThrows(AccessDeniedException.class,
                () -> useCase.getUsersWithAuthority(f.inspector().authorityId(), f.c2()));
        assertEquals(clientOnePermission, useCase.getPermission(
                f.u1().subjectId(), f.inspector().authorityId(), f.c1()).orElseThrow());
        assertThrows(AccessDeniedException.class,
                () -> useCase.getPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c2()));
        List<PermissionView> visiblePermissions = useCase.getPermissions(f.u1().subjectId());
        assertEquals(List.of(clientOnePermission), visiblePermissions);
        assertTrue(useCase.getPermission(SubjectId.of(new UserId(999_999)), f.inspector().authorityId(), f.c1())
                .isEmpty());
        assertTrue(useCase.getPermissions(SubjectId.of(new UserId(999_999))).isEmpty());
        assertTrue(useCase.getPermissions(f.maria().subjectId()).stream()
                .allMatch(permission -> permission.subjectId().equals(f.maria().subjectId())));
    }

    @Test
    void targetScopedReadsRequireAtLeastOneReadRightAndKeepSelfAccountReadable() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        login(useCase, "u2");

        assertThrows(AccessDeniedException.class,
                () -> useCase.getUsersWithAuthority(f.inspector().authorityId(), f.c1()));
        assertThrows(AccessDeniedException.class,
                () -> useCase.getPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        assertThrows(AccessDeniedException.class, () -> useCase.getPermissions(f.u1().subjectId()));
        assertTrue(useCase.getPermissions(f.u2().subjectId()).isEmpty());
    }

    @Test
    void targetScopedReadCannotRevealWhetherAnUnpermittedTargetExists() {
        DelegationFixture f = delegationFixture();
        login(f.useCase(), "maria");

        assertThrows(AccessDeniedException.class,
                () -> f.useCase().getUsersWithAuthority(f.inspector().authorityId(), f.c9()));
        assertThrows(AccessDeniedException.class,
                () -> f.useCase().getPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c9()));
    }

    private static long countPermissionAuditEvents(InMemoryAuditEventStore events, SecurityAction action) {
        return events.events().stream()
                .filter(event -> action.name().equals(event.action()) && event.outcome() == AuditEvent.Outcome.SUCCESS)
                .count();
    }

    private static SecuredObjectId registerTestObject(SecurityUseCase useCase, long id) {
        TestSecuredObject object = new TestSecuredObject(id);
        SecuredObjectId objectId = SecuredObjectId.of(object);
        TEST_BUSINESS_OBJECTS.put(objectId, object);
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object));
        return objectId;
    }

    private static void login(SecurityUseCase useCase, String username) {
        useCase.login(new LoginCommand(username, USER_PASSWORD));
    }

    private static void loginAdmin(SecurityUseCase useCase) {
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, ADMIN_PASSWORD));
    }

    private static void allowForType(SecurityUseCase useCase, String typeId, AuthorityId authorityId) {
        java.util.Set<AuthorityId> authorityIds = new java.util.LinkedHashSet<>(useCase
                .getAllowedAuthorities(typeId).stream()
                .map(de.oopexpert.security.ports.inbound.view.AllowedAuthorityView::authorityId)
                .toList());
        authorityIds.add(authorityId);
        useCase.setAllowedAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(typeId, authorityIds));
    }

    /** Rolle mit einem Einzelrecht, das weder Maria noch Walter besitzen. */
    private static RoleView specialRole(SecurityUseCase useCase) {
        RightView special = useCase.createRight(new CreateRightCommand("SPECIAL"));
        RoleView role = useCase.createRole(new CreateRoleCommand("Special"));
        useCase.addRightToRole(new AddRightToRoleCommand(role.id(), special.authorityId()));
        return role;
    }

    private static PermissionView administratorPermissionOfSeedAdmin(SecurityUseCase useCase) {
        UserView admin = userNamed(useCase, SecurityDefaults.ADMIN_USERNAME);
        AuthorityId adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME).authorityId();
        return useCase.getPermissions(admin.subjectId()).stream()
                .filter(permission -> permission.authorityId().equals(adminRole))
                .findFirst()
                .orElseThrow();
    }

    private static SecurityAssembly fastAssembly() {
        return SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD)
                .withBusinessObjectResolver(id -> java.util.Optional.ofNullable(TEST_BUSINESS_OBJECTS.get(id))));
    }

    /** Assembly mit angemeldetem Seed-Administrator, dessen Initialpasswort bereits geaendert wurde. */
    private static SecurityAssembly adminAssembly() {
        SecurityAssembly assembly = fastAssembly();
        SecurityUseCase useCase = assembly.useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, ADMIN_PASSWORD));
        return assembly;
    }

    private static SecurityAssembly adminAssembly(BusinessObjectResolverPort businessObjectResolver) {
        SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD)
                .withBusinessObjectResolver(businessObjectResolver));
        SecurityUseCase useCase = assembly.useCase();
        useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, ADMIN_PASSWORD));
        return assembly;
    }

    /** Legt einen Benutzer mit der Administrator-Rolle an; angemeldet bleibt der Seed-Administrator. */
    private static UserView makeAdministrator(SecurityAssembly assembly, String username) {
        SecurityUseCase useCase = assembly.useCase();
        UserView user = useCase.createUser(new CreateUserCommand(username, USER_PASSWORD));
        RoleView adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME);
        grant(useCase, new GrantPermissionCommand(
                user.subjectId(),
                adminRole.authorityId(),
                assembly.rootTarget()));
        return user;
    }

    private static void revokeSeedAdminPermission(SecurityUseCase useCase, SecurityAssembly assembly) {
        UserView admin = userNamed(useCase, SecurityDefaults.ADMIN_USERNAME);
        AuthorityId adminRole = useCase.getRolesAsMap().get(SecurityDefaults.ADMIN_ROLE_NAME).authorityId();
        PermissionView permission = useCase.getPermissions(admin.subjectId()).stream()
                .filter(candidate -> candidate.authorityId().equals(adminRole))
                .findFirst()
                .orElseThrow();
        useCase.revokePermission(permission.id());
    }

    @Test
    void managerGrantCeilingAllowsInspectorButBlocksManagerAndManagerRevoke() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of(f.inspector().authorityId())));
        PermissionView managerPermission = useCase.grantPermission(
                new GrantPermissionCommand(f.u2().subjectId(), f.manager().authorityId(), f.c1()));
        login(useCase, "maria");

        PermissionView inspectorPermission = useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u2().subjectId(), f.manager().authorityId(), f.c1())));
        PermissionView mariaManagerPermission = useCase.getPermissions(f.maria().subjectId()).stream()
                .filter(permission -> permission.authorityId().equals(f.manager().authorityId()))
                .findFirst().orElseThrow();
        assertThrows(PrivilegeEscalationException.class,
                () -> useCase.revokePermission(mariaManagerPermission.id()));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.revokePermission(managerPermission.id()));
        useCase.revokePermission(inspectorPermission.id());

        loginAdmin(useCase);
        assertFalse(useCase.hasPermission(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        assertTrue(useCase.hasPermission(f.u2().subjectId(), f.manager().authorityId(), f.c1()));
    }

    @Test
    void grantableAuthoritiesConfigurationCanBeReadReplacedClearedAndEmptySetBlocks() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of(f.inspector().authorityId())));
        assertEquals(List.of(f.inspector().authorityId()), useCase.getGrantableAuthorities(f.c1().typeId()).stream()
                .filter(view -> view.holderRoleId().equals(f.manager().id()))
                .findFirst().orElseThrow().authorities().stream()
                .map(de.oopexpert.security.ports.inbound.view.AllowedAuthorityView::authorityId).toList());
        RightView auditor = useCase.createRight(new CreateRightCommand("AUDIT"));
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of(auditor.authorityId())));
        assertEquals(List.of(auditor.authorityId()), useCase.getGrantableAuthorities(f.c1().typeId()).stream()
                .filter(view -> view.holderRoleId().equals(f.manager().id())).findFirst().orElseThrow()
                .authorities().stream().map(de.oopexpert.security.ports.inbound.view.AllowedAuthorityView::authorityId).toList());
        PermissionView inspectorPermission = grant(useCase,
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1()));
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of()));
        login(useCase, "maria");

        assertThrows(PrivilegeEscalationException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c1())));
        assertThrows(PrivilegeEscalationException.class, () -> useCase.revokePermission(inspectorPermission.id()));

        loginAdmin(useCase);
        useCase.clearGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId()));
        assertTrue(useCase.getGrantableAuthorities(f.c1().typeId()).stream()
                .noneMatch(view -> view.holderRoleId().equals(f.manager().id())));
    }

    @Test
    void grantableAuthoritiesAreRootAdministratorOnlyAndDoNotEnableRoleManagement() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of()));
        RightView grantRight = rightNamed(useCase, SecurityAction.PERMISSION_GRANT.rightName());
        PermissionView walterInspectorPermission = grant(useCase,
                new GrantPermissionCommand(f.u2().subjectId(), f.inspector().authorityId(), f.c1()));
        login(useCase, "maria");

        assertThrows(AccessDeniedException.class, () -> useCase.getGrantableAuthorities(f.c1().typeId()));
        assertThrows(AccessDeniedException.class, () -> useCase.setGrantableAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                        f.manager().id(), f.c1().typeId(), java.util.Set.of())));
        assertThrows(AccessDeniedException.class, () -> useCase.clearGrantableAuthorities(
                new de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand(
                        f.manager().id(), f.c1().typeId())));
        assertThrows(AccessDeniedException.class, () -> useCase.removeRightFromRole(
                new de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand(
                        f.manager().id(), grantRight.authorityId())));

        login(useCase, "walter");
        assertThrows(AccessDeniedException.class, () -> useCase.getGrantableAuthorities(f.c1().typeId()));
        assertThrows(AccessDeniedException.class, () -> useCase.setGrantableAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                        f.manager().id(), f.c1().typeId(), java.util.Set.of())));
        assertDoesNotThrow(() -> useCase.revokePermission(walterInspectorPermission.id()));
        loginAdmin(useCase);
        PermissionView adminGrant = useCase.grantPermission(
                new GrantPermissionCommand(f.u2().subjectId(), f.inspector().authorityId(), f.c1()));
        assertDoesNotThrow(() -> useCase.revokePermission(adminGrant.id()));
    }

    @Test
    void grantableAuthoritiesConfigurationValidatesInputsAndFiltersDeletedAuthorities() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        assertThrows(DomainInvariantException.class, () -> useCase.setGrantableAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                        f.manager().id(), " ", java.util.Set.of())));
        assertThrows(NotFoundException.class, () -> useCase.setGrantableAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                        new de.oopexpert.security.domain.model.ids.RoleId(99_999), f.c1().typeId(), java.util.Set.of())));
        assertThrows(NotFoundException.class, () -> useCase.setGrantableAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                        f.manager().id(), f.c1().typeId(), java.util.Set.of(new AuthorityId(
                                de.oopexpert.security.domain.model.ids.AuthorityType.RIGHT, 99_999)))));
        useCase.setGrantableAuthorities(new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(
                f.manager().id(), f.c1().typeId(), java.util.Set.of(f.inspector().authorityId())));
        useCase.deleteRole(new DeleteRoleCommand(f.inspector().id()));

        assertTrue(useCase.getGrantableAuthorities(f.c1().typeId()).stream()
                .filter(view -> view.holderRoleId().equals(f.manager().id())).findFirst().orElseThrow()
                .authorities().isEmpty());
    }

    @Test
    void managerWithoutCeilingKeepsExistingGrantBehaviorAndCannotGrantInOtherTenant() {
        DelegationFixture f = delegationFixture();
        SecurityUseCase useCase = f.useCase();
        login(useCase, "maria");

        assertDoesNotThrow(() -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.manager().authorityId(), f.c1())));
        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(
                new GrantPermissionCommand(f.u1().subjectId(), f.inspector().authorityId(), f.c2())));
    }

    private static PermissionView grant(SecurityUseCase useCase, GrantPermissionCommand command) {
        java.util.Set<AuthorityId> authorityIds = new java.util.LinkedHashSet<>(useCase
                .getAllowedAuthorities(command.target().typeId()).stream()
                .map(de.oopexpert.security.ports.inbound.view.AllowedAuthorityView::authorityId)
                .toList());
        authorityIds.add(command.authorityId());
        useCase.setAllowedAuthorities(new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(
                command.target().typeId(), authorityIds));
        return useCase.grantPermission(command);
    }

    private static UserView userNamed(SecurityUseCase useCase, String name) {
        return useCase.getUsers().stream()
                .filter(user -> name.equals(user.name()))
                .findFirst()
                .orElseThrow();
    }

    private static RightView rightNamed(SecurityUseCase useCase, String name) {
        return useCase.getRights().stream()
                .filter(right -> name.equals(right.name()))
                .findFirst()
                .orElseThrow();
    }

    private static SecuredObjectId groupTarget(GroupView group) {
        return new SecuredObjectId(group.id().value(), Group.class.getName());
    }

    private static final class FailingPermissionRepository implements PermissionRepositoryPort {

        private final InMemoryPermissionRepository delegate;
        private boolean failNextDelete;

        private FailingPermissionRepository(InMemorySecurityDatabase database) {
            delegate = new InMemoryPermissionRepository(database);
        }

        @Override
        public java.util.Optional<Permission> findById(PermissionId permissionId) {
            return delegate.findById(permissionId);
        }

        @Override
        public java.util.Optional<Permission> findByTriple(
                AbstractUser subject,
                AbstractRight authority,
                SecuredObjectId target) {
            return delegate.findByTriple(subject, authority, target);
        }

        @Override
        public List<Permission> findBySubject(AbstractUser subject) {
            return delegate.findBySubject(subject);
        }

        @Override
        public List<Permission> findAll() {
            return delegate.findAll();
        }

        @Override
        public Permission save(Permission permission) {
            return delegate.save(permission);
        }

        @Override
        public void delete(Permission permission) {
            if (failNextDelete) {
                failNextDelete = false;
                throw new IllegalStateException("injected permission delete failure");
            }
            delegate.delete(permission);
        }
    }

    private record TestSecuredObject(long id) implements SecuredObject {

        @Override
        public long getId() {
            return id;
        }

        @Override
        public String getTypeId() {
            return TestSecuredObject.class.getName();
        }
    }
}
