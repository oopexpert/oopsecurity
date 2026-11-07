package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.PrivilegeEscalationException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.UserView;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Prueft, dass der Service die Selbstabsicherung korrekt einsetzt: jede Aktion fragt den Guard,
 * Lesezugriffe werden gefiltert, Eskalations- und Systemobjektregeln werden angewendet.
 */
class SecurityApplicationServiceAccessTest {

    private static final GroupId GROUP_ID = new GroupId(1);
    private static final SubjectId ALICE_ID = SubjectId.of(new UserId(1));
    private static final SubjectId PRINCIPAL_ID = SubjectId.of(new UserId(99));
    private static final AuthorityId READ_ID = AuthorityId.of(new RightId(1));

    private static AccessDeniedException denied() {
        return new AccessDeniedException("test");
    }

    // ---- Mutationen verlangen die passende Aktion ----

    @Test
    void createUserRequiresUserCreate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.USER_CREATE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.createUser(new CreateUserCommand("alice", "secret123")));

        verifyNoInteractions(h.userRepository, h.passwordHasher, h.idGenerator);
    }

    @Test
    void updateUserRequiresUserUpdate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.USER_UPDATE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.updateUser(new UpdateUserCommand(new UserId(1), "alice", null)));

        verifyNoInteractions(h.userRepository, h.passwordHasher);
    }

    @Test
    void deleteUserRequiresUserDelete() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.USER_DELETE), any());

        assertThrows(AccessDeniedException.class, () -> h.service.deleteUser(new UserId(1)));

        verifyNoInteractions(h.userRepository, h.permissionRepository);
    }

    @Test
    void revokeUserSessionsRequiresAdministratorBeforeLookingUpUserOrTokens() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).requireAdministrator(
                eq(SecurityAction.USER_CLI_SESSIONS_REVOKE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.revokeUserCliSessions(new RevokeUserCliSessionsCommand(new UserId(7))));

        verifyNoInteractions(h.userRepository, h.sessionTokens);
    }

    @Test
    void createGroupRequiresGroupCreate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.GROUP_CREATE), any());

        assertThrows(AccessDeniedException.class, () -> h.service.createGroup(new CreateGroupCommand("team")));

        verifyNoInteractions(h.userRepository);
    }

    @Test
    void userAndGroupHandlersCheckAccessBeforeReadingCommandContents() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.USER_CREATE), any());
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.GROUP_CREATE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.createUser(new CreateUserCommand(null, null)));
        assertThrows(AccessDeniedException.class,
                () -> h.service.createGroup(new CreateGroupCommand(null)));

        verifyNoInteractions(h.userRepository, h.userValidation, h.idGenerator, h.passwordHasher);
    }

    @Test
    void renameGroupRequiresGroupUpdate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.GROUP_UPDATE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.renameGroup(new RenameGroupCommand(GROUP_ID, "renamed")));

        verifyNoInteractions(h.userRepository);
    }

    @Test
    void deleteGroupRequiresGroupDelete() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.GROUP_DELETE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.deleteGroup(new DeleteGroupCommand(GROUP_ID)));

        verifyNoInteractions(h.userRepository, h.permissionRepository);
    }

    @Test
    void addMemberRequiresGroupMemberAdd() {
        ServiceHarness h = new ServiceHarness();
        Group group = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(group));
        doThrow(denied()).when(h.guard).requireOrAdministrator(
                eq(SecurityAction.GROUP_MEMBER_ADD), any(), eq(h.rootTarget));

        assertThrows(AccessDeniedException.class,
                () -> h.service.addMember(new AddMemberCommand(GROUP_ID, ALICE_ID)));

        verify(h.userRepository).findGroupById(GROUP_ID);
        verify(h.userRepository, never()).findById(any());
    }

    @Test
    void removeMemberRequiresGroupMemberRemove() {
        ServiceHarness h = new ServiceHarness();
        Group group = group(1, "team");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(group));
        doThrow(denied()).when(h.guard).requireOrAdministrator(
                eq(SecurityAction.GROUP_MEMBER_REMOVE), any(), eq(h.rootTarget));

        assertThrows(AccessDeniedException.class,
                () -> h.service.removeMember(new RemoveMemberCommand(GROUP_ID, ALICE_ID)));

        verify(h.userRepository).findGroupById(GROUP_ID);
        verify(h.userRepository, never()).findById(any());
    }

    @Test
    void createRightRequiresRightCreate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.RIGHT_CREATE), any());

        assertThrows(AccessDeniedException.class, () -> h.service.createRight(new CreateRightCommand("READ")));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void renameRightRequiresRightUpdate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.RIGHT_UPDATE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.renameRight(new RenameRightCommand(new RightId(1), "renamed")));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void deleteRightRequiresRightDelete() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.RIGHT_DELETE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.deleteRight(new DeleteRightCommand(new RightId(1))));

        verifyNoInteractions(h.rightRepository, h.permissionRepository);
    }

    @Test
    void createRoleRequiresRoleCreate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ROLE_CREATE), any());

        assertThrows(AccessDeniedException.class, () -> h.service.createRole(new CreateRoleCommand("Reader")));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void renameRoleRequiresRoleUpdate() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ROLE_UPDATE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.renameRole(new RenameRoleCommand(new RoleId(1), "renamed")));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void deleteRoleRequiresRoleDelete() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ROLE_DELETE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.deleteRole(new DeleteRoleCommand(new RoleId(1))));

        verifyNoInteractions(h.rightRepository, h.permissionRepository);
    }

    @Test
    void addRightToRoleRequiresRoleRightAdd() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ROLE_RIGHT_ADD), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.addRightToRole(new AddRightToRoleCommand(new RoleId(1), READ_ID)));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void removeRightFromRoleRequiresRoleRightRemove() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ROLE_RIGHT_REMOVE), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.removeRightFromRole(new RemoveRightFromRoleCommand(new RoleId(1), READ_ID)));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void registerSecuredObjectRequiresRegisterAction() {
        ServiceHarness h = new ServiceHarness();
        SecuredObject object = mock(SecuredObject.class);
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.SECURED_OBJECT_REGISTER), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.registerSecuredObject(new RegisterSecuredObjectCommand(object)));

        verifyNoInteractions(h.securedObjectResolver);
    }

    @Test
    void unregisterSecuredObjectRequiresUnregisterAction() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.SECURED_OBJECT_UNREGISTER), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.unregisterSecuredObject(new UnregisterSecuredObjectCommand(target(1))));

        verifyNoInteractions(h.securedObjectResolver, h.permissionRepository);
    }

    @Test
    void grantPermissionRequiresPermissionGrant() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.PERMISSION_GRANT), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verifyNoInteractions(h.permissionRepository, h.userRepository);
    }

    @Test
    void revokePermissionRequiresPermissionRevoke() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.PERMISSION_REVOKE), any());

        assertThrows(AccessDeniedException.class, () -> h.service.revokePermission(new PermissionId(1)));

        verifyNoInteractions(h.permissionRepository);
    }

    @Test
    void getUsersWithAuthorityRequiresPermissionRead() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.PERMISSION_READ), any());

        assertThrows(AccessDeniedException.class, () -> h.service.getUsersWithAuthority(READ_ID, target(1)));

        verifyNoInteractions(h.userRepository);
    }

    @Test
    void allowedAuthorityQueriesAndUpdatesRequireTheirOwnActionsBeforeRepositoryAccess() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ALLOWED_AUTHORITIES_SET), any());

        assertThrows(AccessDeniedException.class, () -> h.service.setAllowedAuthorities(
                new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand("example.Document", Set.of())));

        verifyNoInteractions(h.allowedAuthorities);
    }

    @Test
    void allowedAuthorityQueryRequiresItsOwnActionBeforeRepositoryAccess() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.ALLOWED_AUTHORITIES_READ), any());

        assertThrows(AccessDeniedException.class, () -> h.service.getAllowedAuthorities("example.Document"));

        verifyNoInteractions(h.allowedAuthorities);
    }

    @Test
    void mutationsCheckTheRootTarget() {
        ServiceHarness h = new ServiceHarness();
        when(h.idGenerator.nextGroupId()).thenReturn(new GroupId(5));

        h.service.createGroup(new CreateGroupCommand("team"));

        verify(h.guard).require(SecurityAction.GROUP_CREATE, h.rootTarget);
    }

    // ---- Gefilterte Lesezugriffe ----

    @Test
    void getUsersWithoutUserReadReturnsOnlyThePrincipal() {
        ServiceHarness h = new ServiceHarness();
        when(h.guard.isPermitted(SecurityAction.USER_READ, h.rootTarget)).thenReturn(false);
        when(h.userRepository.findUserById(new UserId(99))).thenReturn(Optional.of(h.principal));

        List<UserView> users = h.service.getUsers();

        assertEquals(List.of(new UserView(new UserId(99), "principal", false)), users);
        verify(h.userRepository, never()).findAllUsers();
    }

    @Test
    void getUserOfSomeoneElseWithoutUserReadIsEmpty() {
        ServiceHarness h = new ServiceHarness();
        when(h.guard.isPermitted(SecurityAction.USER_READ, h.rootTarget)).thenReturn(false);
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(user(1, "alice")));
        when(h.userRepository.findUserById(new UserId(99))).thenReturn(Optional.of(h.principal));

        assertTrue(h.service.getUser(new UserId(1)).isEmpty());
        assertTrue(h.service.getUser(new UserId(99)).isPresent());
    }

    @Test
    void getGroupsWithoutGroupReadReturnsOnlyGroupsOfThePrincipal() {
        ServiceHarness h = new ServiceHarness();
        Group own = group(1, "own");
        Group foreign = group(2, "foreign");
        when(h.guard.isPermittedOrAdministrator(
                eq(SecurityAction.GROUP_READ), any(), eq(h.rootTarget))).thenReturn(false);
        when(h.userRepository.findAllGroups()).thenReturn(List.of(own, foreign));
        when(h.subjectHierarchyResolver.effectiveSubjects(eq(h.principal), any()))
                .thenReturn(Set.<AbstractUser>of(h.principal, own));

        List<GroupView> groups = h.service.getGroups();

        assertEquals(List.of("own"), groups.stream().map(GroupView::name).toList());
    }

    @Test
    void getGroupWithoutGroupReadIsEmptyForForeignGroup() {
        ServiceHarness h = new ServiceHarness();
        Group foreign = group(2, "foreign");
        when(h.guard.isPermittedOrAdministrator(
                eq(SecurityAction.GROUP_READ), any(), eq(h.rootTarget))).thenReturn(false);
        when(h.userRepository.findGroupById(new GroupId(2))).thenReturn(Optional.of(foreign));
        when(h.subjectHierarchyResolver.effectiveSubjects(eq(h.principal), any()))
                .thenReturn(Set.<AbstractUser>of(h.principal));

        assertTrue(h.service.getGroup(new GroupId(2)).isEmpty());
    }

    @Test
    void authoritiesAreHiddenWithoutAuthorityRead() {
        ServiceHarness h = new ServiceHarness();
        when(h.guard.isPermitted(SecurityAction.AUTHORITY_READ, h.rootTarget)).thenReturn(false);

        assertTrue(h.service.getRights().isEmpty());
        assertTrue(h.service.getRoles().isEmpty());
        assertTrue(h.service.getRolesAsMap().isEmpty());
        assertTrue(h.service.getRight(new RightId(1)).isEmpty());
        assertTrue(h.service.getRole(new RoleId(1)).isEmpty());

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void permissionsOfSomeoneElseRequirePermissionRead() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.PERMISSION_READ), any());

        assertThrows(AccessDeniedException.class, () -> h.service.getPermissions(ALICE_ID));
        assertThrows(AccessDeniedException.class, () -> h.service.getEffectivePermissions(ALICE_ID));
        assertThrows(AccessDeniedException.class, () -> h.service.hasPermission(ALICE_ID, READ_ID, target(1)));
        assertThrows(AccessDeniedException.class,
                () -> h.service.getPermission(ALICE_ID, READ_ID, target(1)));
        assertThrows(AccessDeniedException.class,
                () -> h.service.getPermittedSecuredObjects(ALICE_ID, READ_ID, SecuritySystem.class));
    }

    @Test
    void ownPermissionsNeedNoPermissionRead() {
        ServiceHarness h = new ServiceHarness();
        doThrow(denied()).when(h.guard).require(eq(SecurityAction.PERMISSION_READ), any());
        Right read = right(1, "READ");
        when(h.userRepository.findById(PRINCIPAL_ID)).thenReturn(Optional.of(h.principal));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        h.allowAuthority(READ_ID);
        when(h.authorizationPolicy.isPermitted(eq(h.principal), eq(read), eq(target(1)), any(), any()))
                .thenReturn(true);

        assertTrue(h.service.hasPermission(PRINCIPAL_ID, READ_ID, target(1)));
        assertTrue(h.service.getPermissions(PRINCIPAL_ID).isEmpty());

        verify(h.guard, never()).require(eq(SecurityAction.PERMISSION_READ), any());
    }

    // ---- Eskalationsschutz ----

    @Test
    void addMemberStopsWhenMembershipWouldEscalate() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        doThrow(new PrivilegeEscalationException("SECRET")).when(h.accessPolicy)
                .assertNoEscalationForMembership(eq(h.principal), eq(team), eq(h.rootTarget), any(), any());

        assertThrows(PrivilegeEscalationException.class,
                () -> h.service.addMember(new AddMemberCommand(GROUP_ID, ALICE_ID)));

        assertTrue(team.getMembers().isEmpty());
        verify(h.userRepository, never()).save(any());
    }

    @Test
    void removeMemberStopsWhenMembershipChangeWouldEscalate() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        team.addMember(alice);
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        doThrow(new PrivilegeEscalationException("SECRET")).when(h.accessPolicy)
                .assertNoEscalationForMembership(any(), any(), any(), any(), any());

        assertThrows(PrivilegeEscalationException.class,
                () -> h.service.removeMember(new RemoveMemberCommand(GROUP_ID, ALICE_ID)));

        assertTrue(team.getMembers().contains(alice));
    }

    @Test
    void grantPermissionStopsWhenGrantWouldEscalate() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));
        h.allowAuthority(READ_ID);
        doThrow(new PrivilegeEscalationException("READ")).when(h.accessPolicy)
                .assertNoEscalation(eq(h.principal), eq(read), eq(target(1)), eq(h.rootTarget), any(), any());

        assertThrows(PrivilegeEscalationException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void grantPermissionOfExistingPermissionSkipsEscalationCheck() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));
        h.allowAuthority(READ_ID);
        when(h.permissionRepository.findByTriple(alice, read, target(1)))
                .thenReturn(Optional.of(permission(2, alice, read, target(1))));

        h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1)));

        verifyNoInteractions(h.accessPolicy);
    }

    @Test
    void revokePermissionStopsWhenRevokeWouldEscalate() {
        ServiceHarness h = new ServiceHarness();
        Permission permission = permission(3, user(1, "alice"), right(1, "SECRET"), target(1));
        when(h.permissionRepository.findById(new PermissionId(3))).thenReturn(Optional.of(permission));
        doThrow(new PrivilegeEscalationException("SECRET")).when(h.accessPolicy)
                .assertNoEscalation(any(), any(), any(), any(), any(), any());

        assertThrows(PrivilegeEscalationException.class, () -> h.service.revokePermission(new PermissionId(3)));

        verify(h.permissionRepository, never()).delete(any());
    }

    @Test
    void addRightToRoleStopsWhenRoleChangeWouldEscalate() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");
        when(h.rightRepository.findRoleById(new RoleId(1))).thenReturn(Optional.of(reader));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        doThrow(new PrivilegeEscalationException("READ")).when(h.accessPolicy)
                .assertNoEscalationForRoleChange(eq(h.principal), eq(reader), eq(read), eq(h.rootTarget), any(), any());

        assertThrows(PrivilegeEscalationException.class,
                () -> h.service.addRightToRole(new AddRightToRoleCommand(new RoleId(1), READ_ID)));

        assertTrue(reader.getContainedRights().isEmpty());
        verify(h.rightRepository, never()).save(any());
    }

    // ---- Letzter Administrator ----

    @Test
    void removeMemberIsRolledBackWhenNoAdministratorWouldRemain() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        team.addMember(alice);
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertAdministratorRemains(eq(h.rootTarget), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class,
                () -> h.service.removeMember(new RemoveMemberCommand(GROUP_ID, ALICE_ID)));

        assertTrue(team.getMembers().contains(alice));
        verify(h.userRepository, never()).save(any());
    }

    @Test
    void removeRightFromRoleIsRolledBackWhenNoAdministratorWouldRemain() {
        ServiceHarness h = new ServiceHarness();
        Role boss = role(1, "Boss");
        Right adminRight = right(1, "SECURITY_ADMIN");
        boss.addRight(adminRight);
        when(h.rightRepository.findRoleById(new RoleId(1))).thenReturn(Optional.of(boss));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(adminRight));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertAdministratorRemains(eq(h.rootTarget), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class,
                () -> h.service.removeRightFromRole(new RemoveRightFromRoleCommand(new RoleId(1), READ_ID)));

        assertTrue(boss.getContainedRights().contains(adminRight));
        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void removeMemberOfNonMemberDoesNotAddThemOnRollback() {
        ServiceHarness h = new ServiceHarness();
        Group team = group(1, "team");
        User alice = user(1, "alice");
        when(h.userRepository.findGroupById(GROUP_ID)).thenReturn(Optional.of(team));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertAdministratorRemains(any(), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class,
                () -> h.service.removeMember(new RemoveMemberCommand(GROUP_ID, ALICE_ID)));

        assertFalse(team.getMembers().contains(alice));
    }

    // ---- Systemobjekte ----

    @Test
    void updateUserStopsForProtectedRename() {
        ServiceHarness h = new ServiceHarness();
        User admin = user(1, "security_admin");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(admin));
        doThrow(new SystemObjectProtectedException("security_admin")).when(h.accessPolicy)
                .assertUserRenamable(eq(admin), any());

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.updateUser(new UpdateUserCommand(new UserId(1), "other", null)));

        assertEquals("security_admin", admin.getName());
        verify(h.userRepository, never()).save(any());
    }

    @Test
    void deleteUserStopsForProtectedUser() {
        ServiceHarness h = new ServiceHarness();
        User admin = user(1, "security_admin");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(admin));
        doThrow(new SystemObjectProtectedException("security_admin")).when(h.accessPolicy)
                .assertUserDeletable(admin);

        assertThrows(SystemObjectProtectedException.class, () -> h.service.deleteUser(new UserId(1)));

        verify(h.userRepository, never()).delete(any());
    }

    @Test
    void roleChangesStopForProtectedRole() {
        ServiceHarness h = new ServiceHarness();
        Role admin = role(1, "Security Administrator");
        Right read = right(1, "READ");
        when(h.rightRepository.findRoleById(new RoleId(1))).thenReturn(Optional.of(admin));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        doThrow(new SystemObjectProtectedException("Security Administrator")).when(h.accessPolicy)
                .assertRoleModifiable(admin);

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.addRightToRole(new AddRightToRoleCommand(new RoleId(1), READ_ID)));
        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.removeRightFromRole(new RemoveRightFromRoleCommand(new RoleId(1), READ_ID)));

        verify(h.rightRepository, never()).save(any());
    }

    // ---- Eigenes Passwort ueber updateUser ----

    @Test
    void updateUserOfOwnAccountClearsPendingPasswordChange() {
        ServiceHarness h = new ServiceHarness();
        User self = user(99, "principal");
        self.requirePasswordChange();
        when(h.userRepository.findUserById(new UserId(99))).thenReturn(Optional.of(self));
        when(h.passwordHasher.hash("newsecret1")).thenReturn("new-hash");

        h.service.updateUser(new UpdateUserCommand(new UserId(99), "principal", "newsecret1"));

        assertEquals("new-hash", self.getPasswordHash());
        assertFalse(self.isPasswordChangeRequired());
    }
}
