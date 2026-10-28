package de.oopexpert.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.LastAdminDeleteException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.exception.NotAuthenticatedException;
import de.oopexpert.security.domain.model.exception.PasswordChangeRequiredException;
import de.oopexpert.security.domain.model.exception.PrivilegeEscalationException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.exception.UserAlreadyExistsException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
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

    // ---- Anmeldung und Bootstrap ----

    @Test
    void generatedInitialAdminPasswordLetsAdminLogin() {
        SecurityAssembly assembly = SecurityAssembly.create();
        SecurityUseCase useCase = assembly.useCase();
        String initial = assembly.initialAdminPassword().orElseThrow();

        LoginSession session = useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, initial));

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
    void groupMaintainerCanManageGroupsButNothingElse() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        UserView maintainer = useCase.createUser(new CreateUserCommand("maintainer", USER_PASSWORD));
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RoleView groupMaintainer = useCase.getRolesAsMap().get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        useCase.grantPermission(new GrantPermissionCommand(
                maintainer.subjectId(),
                groupMaintainer.authorityId(),
                assembly.rootTarget()));

        useCase.login(new LoginCommand("maintainer", USER_PASSWORD));

        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));
        assertEquals(3, useCase.getUsers().size());
        assertTrue(useCase.getGroup(team.id()).orElseThrow().members().contains(alice.subjectId()));
        useCase.removeMember(new RemoveMemberCommand(team.id(), alice.subjectId()));

        assertThrows(AccessDeniedException.class,
                () -> useCase.createUser(new CreateUserCommand("carol", USER_PASSWORD)));
        assertThrows(AccessDeniedException.class, () -> useCase.createRole(new CreateRoleCommand("Role")));
        assertThrows(AccessDeniedException.class, () -> useCase.grantPermission(new GrantPermissionCommand(
                alice.subjectId(),
                groupMaintainer.authorityId(),
                assembly.rootTarget())));
        assertThrows(AccessDeniedException.class, () -> useCase.deleteUser(alice.id()));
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
        assertTrue(rightNames.contains(SecurityDefaults.ADMIN_RIGHT_NAME));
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
        useCase.grantPermission(new GrantPermissionCommand(carol.subjectId(), granter.authorityId(), root));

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
        useCase.grantPermission(new GrantPermissionCommand(admins.subjectId(), admin.authorityId(), root));
        useCase.grantPermission(new GrantPermissionCommand(
                maintainer.subjectId(),
                groupMaintainer.authorityId(),
                root));

        useCase.login(new LoginCommand("maintainer", USER_PASSWORD));

        assertThrows(PrivilegeEscalationException.class,
                () -> useCase.addMember(new AddMemberCommand(admins.id(), alice.subjectId())));
        useCase.addMember(new AddMemberCommand(harmless.id(), alice.subjectId()));
        assertThrows(PrivilegeEscalationException.class,
                () -> useCase.removeMember(new RemoveMemberCommand(admins.id(), maintainer.subjectId())));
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
        useCase.grantPermission(new GrantPermissionCommand(ops.subjectId(), adminRole.authorityId(), assembly.rootTarget()));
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
        useCase.grantPermission(new GrantPermissionCommand(alice.subjectId(), boss.authorityId(), assembly.rootTarget()));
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

        useCase.grantPermission(new GrantPermissionCommand(team.subjectId(), reader.authorityId(), root));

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
        useCase.grantPermission(new GrantPermissionCommand(team.subjectId(), read.authorityId(), root));

        assertFalse(useCase.hasPermission(bob.subjectId(), read.authorityId(), root));
    }

    @Test
    void permittedSecuredObjectsContainRootForPermittedUser() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        UserView alice = useCase.createUser(new CreateUserCommand("alice", USER_PASSWORD));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        useCase.grantPermission(new GrantPermissionCommand(alice.subjectId(), read.authorityId(), root));

        List<SecuredObject> permitted = useCase.getPermittedSecuredObjects(
                alice.subjectId(),
                read.authorityId(),
                SecuritySystem.class);

        assertEquals(1, permitted.size());
        assertEquals(root, SecuredObjectId.of(permitted.get(0)));
    }

    @Test
    void grantingTheSamePermissionTwiceIsIdempotent() {
        SecurityAssembly assembly = adminAssembly();
        SecurityUseCase useCase = assembly.useCase();
        SecuredObjectId root = assembly.rootTarget();
        GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
        RightView read = useCase.createRight(new CreateRightCommand("READ"));
        GrantPermissionCommand command = new GrantPermissionCommand(team.subjectId(), read.authorityId(), root);

        PermissionView first = useCase.grantPermission(command);
        PermissionView second = useCase.grantPermission(command);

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
        useCase.grantPermission(new GrantPermissionCommand(organisation.subjectId(), readAll.authorityId(), root));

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
        useCase.grantPermission(new GrantPermissionCommand(alice.subjectId(), superWriter.authorityId(), root));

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

    // ---- Hilfsmethoden ----

    private static SecurityAssembly fastAssembly() {
        return SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD));
    }

    /** Assembly mit angemeldetem Seed-Administrator, dessen Initialpasswort bereits geaendert wurde. */
    private static SecurityAssembly adminAssembly() {
        SecurityAssembly assembly = fastAssembly();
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
        useCase.grantPermission(new GrantPermissionCommand(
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
}
