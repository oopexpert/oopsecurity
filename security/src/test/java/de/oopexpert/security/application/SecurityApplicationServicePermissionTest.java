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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AuthorityNotAllowedForTypeException;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.SubjectType;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand;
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
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertPermissionAudit(event.getValue(), SecurityAction.PERMISSION_GRANT, target(1),
                "USER#1 alice", "RIGHT#1 READ");
        InOrder order = inOrder(h.permissionRepository, h.audit);
        order.verify(h.permissionRepository).save(any(Permission.class));
        order.verify(h.audit).publish(any(AuditEvent.class));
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
        verify(h.audit, never()).publish(any());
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

    // ---- Vergeben/Entziehen mit Zielrecht (kein Wurzelrecht) ----

    @Test
    void grantPermissionOnTargetCreatesAndSavesNewPermission() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_GRANT);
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
        verify(h.permissionRepository).save(any(Permission.class));
    }

    @Test
    void grantPermissionOnTargetReturnsExistingPermissionAfterEscalationCheckWithoutSaving() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_GRANT);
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
        verify(h.accessPolicy).assertNoEscalation(
                eq(h.principal), eq(read), eq(target(1)), eq(h.rootTarget), any(), any());
        verify(h.permissionRepository, never()).save(any());
        verify(h.audit, never()).publish(any());
    }

    @Test
    void grantPermissionOnTargetRejectsAuthorityNotAllowedForTypeBeforeEscalationCheck() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_GRANT);
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(user(1, "alice")));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));

        assertThrows(AuthorityNotAllowedForTypeException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.permissionRepository, never()).save(any());
        verify(h.accessPolicy, never()).assertNoEscalation(any(), any(), any(), any(), any(), any());
    }

    @Test
    void grantPermissionOnTargetFailsForUnknownSubjectWithNotFound() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_GRANT);
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));

        assertThrows(NotFoundException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void grantPermissionOnTargetFailsForUnknownOrDeletedAuthorityWithNotFound() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_GRANT);
        Right deleted = right(1, "READ");
        deleted.markDeleted();
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(user(1, "alice")));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(deleted));

        assertThrows(NotFoundException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.permissionRepository, never()).save(any());
    }

    @Test
    void revokePermissionOnTargetDeletesPermissionAfterAllChecks() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_REVOKE);
        Permission permission = permission(3, user(1, "alice"), right(1, "READ"), target(1));
        when(h.permissionRepository.findById(new PermissionId(3))).thenReturn(Optional.of(permission));

        h.service.revokePermission(new PermissionId(3));

        InOrder order = inOrder(h.accessPolicy, h.administrationPolicy, h.permissionRepository);
        order.verify(h.accessPolicy).assertNoEscalation(
                eq(h.principal), eq(permission.getAuthority()), eq(target(1)), eq(h.rootTarget), any(), any());
        order.verify(h.administrationPolicy).assertCanRevoke(eq(permission), any(), any(), any());
        order.verify(h.permissionRepository).delete(permission);
    }

    @Test
    void revokePermissionAuditsTheStoredSubjectAndAuthorityAfterDelete() {
        ServiceHarness h = new ServiceHarness();
        Permission permission = permission(3, user(1, "alice"), right(1, "READ"), target(1));
        when(h.permissionRepository.findById(new PermissionId(3))).thenReturn(Optional.of(permission));

        h.service.revokePermission(new PermissionId(3));

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertPermissionAudit(event.getValue(), SecurityAction.PERMISSION_REVOKE, target(1),
                "USER#1 alice", "RIGHT#1 READ");
        InOrder order = inOrder(h.permissionRepository, h.audit);
        order.verify(h.permissionRepository).delete(permission);
        order.verify(h.audit).publish(any(AuditEvent.class));
    }

    @Test
    void failedPermissionMutationsDoNotPublishSuccessEvents() {
        ServiceHarness grant = new ServiceHarness();
        when(grant.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(user(1, "alice")));
        when(grant.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));
        when(grant.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));

        assertThrows(AuthorityNotAllowedForTypeException.class,
                () -> grant.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        ServiceHarness revoke = new ServiceHarness();
        Permission permission = permission(3, user(1, "alice"), right(1, "ADMIN"), target(1));
        when(revoke.permissionRepository.findById(new PermissionId(3))).thenReturn(Optional.of(permission));
        doThrow(new LastAdminRightRevokeException()).when(revoke.administrationPolicy)
                .assertCanRevoke(eq(permission), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class, () -> revoke.service.revokePermission(new PermissionId(3)));

        verify(grant.audit, never()).publish(any());
        verify(revoke.audit, never()).publish(any());
    }

    @Test
    void grantPermissionDoesNotPublishSuccessWhenSaveFails() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        h.allowAuthority(READ_ID);
        when(h.securedObjectResolver.resolve(target(1))).thenReturn(Optional.of(mock(SecuredObject.class)));
        when(h.idGenerator.nextPermissionId()).thenReturn(new PermissionId(9));
        doThrow(new IllegalStateException("save failed")).when(h.permissionRepository).save(any(Permission.class));

        assertThrows(IllegalStateException.class,
                () -> h.service.grantPermission(new GrantPermissionCommand(ALICE_ID, READ_ID, target(1))));

        verify(h.audit, never()).publish(any());
    }

    private static void assertPermissionAudit(
            AuditEvent event, SecurityAction action, SecuredObjectId target, String subject, String authority) {
        assertEquals("principal", event.principal());
        assertEquals(action.name(), event.action());
        assertEquals(target.typeId() + "#" + target.id(), event.target());
        assertEquals(AuditEvent.Outcome.SUCCESS, event.outcome());
        assertEquals("subject=" + subject + "; authority=" + authority, event.details());
    }

    @Test
    void grantableAuthoritiesConfigurationValidatesAndReadsActiveRolesAndAuthorities() {
        ServiceHarness h = new ServiceHarness();
        Role manager = role(1, "Manager");
        Right inspect = right(2, "INSPECT");
        when(h.rightRepository.findRoleById(new RoleId(1))).thenReturn(Optional.of(manager));
        when(h.rightRepository.findById(inspect.getAuthorityId())).thenReturn(Optional.of(inspect));
        when(h.grantableAuthorities.findGrantableAuthorities("Client"))
                .thenReturn(java.util.Map.of(new RoleId(1), Set.of(inspect.getAuthorityId())));

        h.service.setGrantableAuthorities(new SetGrantableAuthoritiesCommand(
                new RoleId(1), "Client", Set.of(inspect.getAuthorityId())));

        assertEquals("Manager", h.service.getGrantableAuthorities("Client").get(0).holderRoleName());
        assertEquals(List.of("INSPECT"), h.service.getGrantableAuthorities("Client").get(0).authorities().stream()
                .map(de.oopexpert.security.ports.inbound.view.AllowedAuthorityView::name).toList());
        h.service.clearGrantableAuthorities(new ClearGrantableAuthoritiesCommand(new RoleId(1), "Client"));
        verify(h.grantableAuthorities).setGrantableAuthorities(new RoleId(1), "Client", Set.of(inspect.getAuthorityId()));
        verify(h.grantableAuthorities).clearGrantableAuthorities(new RoleId(1), "Client");
    }

    @Test
    void grantableAuthoritiesRejectBlankTypeUnknownRoleAndUnknownAuthority() {
        ServiceHarness h = new ServiceHarness();
        assertThrows(DomainInvariantException.class, () -> h.service.setGrantableAuthorities(
                new SetGrantableAuthoritiesCommand(new RoleId(1), " ", Set.of())));
        assertThrows(NotFoundException.class, () -> h.service.setGrantableAuthorities(
                new SetGrantableAuthoritiesCommand(new RoleId(1), "Client", Set.of())));

        Role manager = role(1, "Manager");
        when(h.rightRepository.findRoleById(new RoleId(1))).thenReturn(Optional.of(manager));
        AuthorityId missing = AuthorityId.of(new RightId(99));
        when(h.rightRepository.findById(missing)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> h.service.setGrantableAuthorities(
                new SetGrantableAuthoritiesCommand(new RoleId(1), "Client", Set.of(missing))));
        verify(h.grantableAuthorities, never()).setGrantableAuthorities(any(), any(), any());
    }

    @Test
    void grantableAuthoritiesReadFiltersDeletedHolderAndAuthority() {
        ServiceHarness h = new ServiceHarness();
        Role deletedHolder = role(1, "DeletedHolder");
        deletedHolder.markDeleted();
        Role activeHolder = role(2, "ActiveHolder");
        Right deletedAuthority = right(3, "Deleted");
        deletedAuthority.markDeleted();
        when(h.grantableAuthorities.findGrantableAuthorities("Client")).thenReturn(java.util.Map.of(
                new RoleId(1), Set.of(), new RoleId(2), Set.of(deletedAuthority.getAuthorityId())));
        when(h.rightRepository.findRoleById(new RoleId(1))).thenReturn(Optional.of(deletedHolder));
        when(h.rightRepository.findRoleById(new RoleId(2))).thenReturn(Optional.of(activeHolder));
        when(h.rightRepository.findById(deletedAuthority.getAuthorityId())).thenReturn(Optional.of(deletedAuthority));

        var result = h.service.getGrantableAuthorities("Client");

        assertEquals(1, result.size());
        assertEquals("ActiveHolder", result.get(0).holderRoleName());
        assertTrue(result.get(0).authorities().isEmpty());
    }

    private static void withoutRootRight(ServiceHarness h, SecurityAction action) {
        when(h.guard.isPermitted(eq(action), eq(h.rootTarget))).thenReturn(false);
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

    @Test
    void targetScopedPermissionReadReturnsEmptyForUnknownSubjectAndFiltersOtherTargets() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_READ);
        Right read = right(1, "READ");
        User alice = user(1, "alice");
        Permission local = permission(1, alice, read, target(1));
        Permission foreign = permission(2, alice, read, target(2));
        when(h.guard.permittedTargets(SecurityAction.PERMISSION_READ)).thenReturn(Set.of(target(1)));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));
        when(h.permissionRepository.findByTriple(alice, read, target(1))).thenReturn(Optional.of(local));
        when(h.permissionRepository.findBySubject(alice)).thenReturn(List.of(local, foreign));

        assertTrue(h.service.getPermission(new SubjectId(SubjectType.USER, 200), READ_ID, target(1)).isEmpty());
        assertEquals(Optional.of(new PermissionView(new PermissionId(1), ALICE_ID, READ_ID, target(1))),
                h.service.getPermission(ALICE_ID, READ_ID, target(1)));
        assertEquals(List.of(new PermissionView(new PermissionId(1), ALICE_ID, READ_ID, target(1))),
                h.service.getPermissions(ALICE_ID));
    }

    @Test
    void targetScopedPermissionReadRequiresTargetRightBeforeSubjectAndAuthorityLookup() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_READ);
        doThrow(new AccessDeniedException("PERMISSION_READ")).when(h.guard)
                .requireOnTarget(eq(SecurityAction.PERMISSION_READ), eq(h.rootTarget), eq(target(2)), any());

        assertThrows(AccessDeniedException.class,
                () -> h.service.getPermission(ALICE_ID, READ_ID, target(2)));

        verifyNoInteractions(h.userRepository, h.rightRepository, h.permissionRepository);
    }

    @Test
    void targetScopedGetPermissionsFiltersForeignTargetsAndReturnsEmptyForUnknownSubject() {
        ServiceHarness h = new ServiceHarness();
        withoutRootRight(h, SecurityAction.PERMISSION_READ);
        when(h.guard.permittedTargets(SecurityAction.PERMISSION_READ)).thenReturn(Set.of(target(1)));
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Permission local = permission(1, alice, read, target(1));
        Permission foreign = permission(2, alice, read, target(2));
        when(h.userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));
        when(h.permissionRepository.findBySubject(alice)).thenReturn(List.of(local, foreign));

        assertTrue(h.service.getPermissions(new SubjectId(SubjectType.USER, 200)).isEmpty());
        assertEquals(List.of(new PermissionView(new PermissionId(1), ALICE_ID, READ_ID, target(1))),
                h.service.getPermissions(ALICE_ID));
        verify(h.permissionRepository).findBySubject(alice);
    }
}
