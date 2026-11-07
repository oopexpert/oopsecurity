package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AuthorityNotAllowedForTypeException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.SecuredObjectView;
import de.oopexpert.security.ports.inbound.view.UserView;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class SecurityApplicationServicePermissionTest {

    private static final SubjectId ALICE_ID = SubjectId.of(new UserId(1));
    private static final AuthorityId READ_ID = AuthorityId.of(new RightId(1));

    @Test
    void grantPermissionCreatesAndSavesNewPermission() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        h.allowAuthority(READ_ID);
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));
        when(h.idGenerator.nextPermissionId()).thenReturn(new PermissionId(9));
        when(h.permissionRepository.save(any(Permission.class))).thenAnswer(call -> call.getArgument(0));

        PermissionView granted = h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1)));

        assertEquals(new PermissionView(new PermissionId(9), ALICE_ID, READ_ID, target(1)), granted);
        ArgumentCaptor<Permission> saved = ArgumentCaptor.forClass(Permission.class);
        verify(h.permissionRepository).save(saved.capture());
        assertEquals(alice, saved.getValue().getSubject());
        assertEquals(read, saved.getValue().getAuthority());
    }

    @Test
    void grantPermissionReturnsExistingPermissionWithoutSaving() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Permission existing = permission(2, alice, read, target(1));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        h.allowAuthority(READ_ID);
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));
        when(h.permissionRepository.findByTriple(alice, read, target(1))).thenReturn(Optional.of(existing));

        PermissionView granted = h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1)));

        assertEquals(new PermissionView(new PermissionId(2), ALICE_ID, READ_ID, target(1)), granted);
        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void grantPermissionFailsForUnknownTarget() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(user(1, "alice")));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));

        assertThrows(NotFoundException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void grantPermissionRejectsAuthorityNotExplicitlyAllowedForType() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));

        assertThrows(AuthorityNotAllowedForTypeException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void grantPermissionDoesNotInferAllowedRightsFromRoleContentsOrRolesFromRights() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Role reader = new Role(2, "Reader");
        reader.addRight(read);
        AuthorityId readerId = AuthorityId.of(new RoleId(2));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.rightRepository.findById(readerId)).thenReturn(Optional.of(reader));
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));

        h.allowAuthority(readerId);
        assertThrows(AuthorityNotAllowedForTypeException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));
        h.allowAuthority(READ_ID);
        assertThrows(AuthorityNotAllowedForTypeException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, readerId, target(1))));

        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void grantPermissionFailsForUnknownSubject() {
        ServiceHarness h = new ServiceHarness();
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));

        assertThrows(NotFoundException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));
    }

    @Test
    void grantPermissionFailsForUnknownAuthority() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(user(1, "alice")));

        assertThrows(NotFoundException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));
    }

    @Test
    void revokePermissionChecksPolicyBeforeDeleting() {
        ServiceHarness h = new ServiceHarness();
        Permission permission = permission(3, user(1, "alice"), right(1, "READ"), target(1));
        when(h.permissionRepository.findById(new PermissionId(3))).thenReturn(Optional.of(permission));

        h.service.revokePermission(new PermissionId(3));

        InOrder order = inOrder(h.administrationPolicy, h.permissionRepository);
        order.verify(h.administrationPolicy).assertCanRevoke(eq(permission), any(), any(), any());
        order.verify(h.permissionRepository).delete(permission);
    }

    @Test
    void revokePermissionDoesNotDeleteWhenPolicyRejects() {
        ServiceHarness h = new ServiceHarness();
        Permission permission = permission(3, user(1, "alice"), right(1, "ADMIN"), target(1));
        when(h.permissionRepository.findById(new PermissionId(3))).thenReturn(Optional.of(permission));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertCanRevoke(eq(permission), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class, () -> h.service.revokePermission(new PermissionId(3)));

        verify(h.permissionRepository, never()).delete(any());
    }

    @Test
    void revokePermissionFailsForUnknownPermission() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class, () -> h.service.revokePermission(new PermissionId(3)));

        verify(h.permissionRepository, never()).delete(any());
    }

    @Test
    void getPermissionDelegatesToRepositoryWithResolvedEntities() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Permission permission = permission(1, alice, read, target(1));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.permissionRepository.findByTriple(alice, read, target(1))).thenReturn(Optional.of(permission));

        assertEquals(
                Optional.of(new PermissionView(new PermissionId(1), ALICE_ID, READ_ID, target(1))),
                h.service.getPermission(ALICE_ID, READ_ID, target(1)));
        assertEquals(Optional.empty(), h.service.getPermission(ALICE_ID, READ_ID, target(2)));
    }

    @Test
    void getPermissionsReturnsPermissionsOfSubject() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        List<Permission> permissions = List.of(permission(1, alice, right(1, "READ"), target(1)));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.permissionRepository.findBySubject(alice)).thenReturn(permissions);

        assertEquals(
                List.of(new PermissionView(new PermissionId(1), ALICE_ID, READ_ID, target(1))),
                h.service.getPermissions(ALICE_ID));
    }

    @Test
    void getPermissionsFailsForUnknownSubject() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class, () -> h.service.getPermissions(ALICE_ID));
    }

    @Test
    void getEffectivePermissionsFiltersByEffectiveSubjects() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        Group team = group(1, "team");
        Right read = right(1, "READ");
        Permission own = permission(1, alice, read, target(1));
        Permission inherited = permission(2, team, read, target(1));
        Permission foreign = permission(3, bob, read, target(1));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.userRepository.findAllGroups()).thenReturn(List.of(team));
        when(h.permissionRepository.findAll()).thenReturn(List.of(own, inherited, foreign));
        when(h.subjectHierarchyResolver.effectiveSubjects(eq(alice), any()))
                .thenReturn(Set.<AbstractUser>of(alice, team));

        assertEquals(
                List.of(
                        new PermissionView(new PermissionId(1), ALICE_ID, READ_ID, target(1)),
                        new PermissionView(new PermissionId(2), SubjectId.of(new GroupId(1)), READ_ID, target(1))),
                h.service.getEffectivePermissions(ALICE_ID));
    }

    @Test
    void hasPermissionDelegatesToAuthorizationPolicy() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        List<Group> groups = List.of(group(1, "team"));
        List<Permission> permissions = List.of(permission(1, alice, read, target(1)));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.userRepository.findAllGroups()).thenReturn(groups);
        when(h.permissionRepository.findAll()).thenReturn(permissions);
        when(h.authorizationPolicy.isPermitted(alice, read, target(1), permissions, groups)).thenReturn(true);

        assertTrue(h.service.hasPermission(ALICE_ID, READ_ID, target(1)));
        assertFalse(h.service.hasPermission(ALICE_ID, READ_ID, target(2)));
    }

    @Test
    void hasPermissionFailsForUnknownSubject() {
        ServiceHarness h = new ServiceHarness();
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));

        assertThrows(NotFoundException.class, () -> h.service.hasPermission(ALICE_ID, READ_ID, target(1)));
    }

    @Test
    void getPermittedSecuredObjectsReturnsPermittedObjectsOfRequestedType() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        SecuritySystem permittedSystem = new SecuritySystem(1);
        SecuritySystem deniedSystem = new SecuritySystem(2);
        SecuredObjectId permittedId = permittedSystem.securedObjectId();
        SecuredObjectId deniedId = deniedSystem.securedObjectId();
        List<Permission> permissions = List.of(
                permission(1, alice, read, permittedId),
                permission(2, alice, read, deniedId),
                permission(3, alice, read, target(1)));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.permissionRepository.findAll()).thenReturn(permissions);
        when(h.authorizationPolicy.isPermitted(eq(alice), eq(read), eq(permittedId), any(), any())).thenReturn(true);
        when(h.authorizationPolicy.isPermitted(eq(alice), eq(read), eq(target(1)), any(), any())).thenReturn(true);
        when(h.securedObjectResolver.resolve(permittedId)).thenReturn(Optional.<SecuredObject>of(permittedSystem));

        var result = h.service.getPermittedSecuredObjects(ALICE_ID, READ_ID, SecuritySystem.class);

        assertEquals(List.of(new SecuredObjectView(permittedId)), result);
    }

    @Test
    void getPermittedSecuredObjectsReturnsEachObjectOnce() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Right write = right(2, "WRITE");
        SecuritySystem system = new SecuritySystem(1);
        SecuredObjectId id = system.securedObjectId();
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.permissionRepository.findAll()).thenReturn(List.of(
                permission(1, alice, read, id),
                permission(2, alice, write, id)));
        when(h.authorizationPolicy.isPermitted(eq(alice), eq(read), eq(id), any(), any())).thenReturn(true);
        when(h.securedObjectResolver.resolve(id)).thenReturn(Optional.<SecuredObject>of(system));

        assertEquals(1, h.service.getPermittedSecuredObjects(ALICE_ID, READ_ID, SecuritySystem.class).size());
    }

    @Test
    void getPermittedSecuredObjectsSkipsObjectsOfOtherJavaType() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        SecuredObjectId id = new SecuritySystem(1).securedObjectId();
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.permissionRepository.findAll()).thenReturn(List.of(permission(1, alice, read, id)));
        when(h.authorizationPolicy.isPermitted(eq(alice), eq(read), eq(id), any(), any())).thenReturn(true);
        SecuredObject otherType = mock(SecuredObject.class);
        when(otherType.getTypeId()).thenReturn("test.OtherType");
        when(h.securedObjectResolver.resolve(id)).thenReturn(Optional.of(otherType));

        assertTrue(h.service.getPermittedSecuredObjects(ALICE_ID, READ_ID, SecuritySystem.class).isEmpty());
    }

    @Test
    void getPermittedSecuredObjectsRejectsNullType() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NullPointerException.class,
                () -> h.service.getPermittedSecuredObjects(ALICE_ID, READ_ID, null));
    }

    @Test
    void getUsersWithAuthorityReturnsOnlyPermittedUsers() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        Right read = right(1, "READ");
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.userRepository.findAllUsers()).thenReturn(List.of(alice, bob));
        when(h.authorizationPolicy.isPermitted(eq(alice), eq(read), eq(target(1)), any(), any())).thenReturn(true);

        assertEquals(
                List.of(new UserView(new UserId(1), "alice", false)),
                h.service.getUsersWithAuthority(READ_ID, target(1)));
    }

    @Test
    void getUsersWithAuthorityFailsForUnknownAuthority() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class, () -> h.service.getUsersWithAuthority(READ_ID, target(1)));
    }
}
