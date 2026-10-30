package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityApplicationServiceRightAndRoleTest {

    private static final RoleId ROLE_ID = new RoleId(1);
    private static final AuthorityId READ_ID = AuthorityId.of(new RightId(1));

    @Test
    void createRightSavesTrimmedRight() {
        ServiceHarness h = new ServiceHarness();
        when(h.idGenerator.nextRightId()).thenReturn(new RightId(3));

        RightView created = h.service.createRight(new CreateRightCommand(" READ "));

        assertEquals(new RightId(3), created.id());
        assertEquals("READ", created.name());
        ArgumentCaptor<Right> saved = ArgumentCaptor.forClass(Right.class);
        verify(h.rightRepository).save(saved.capture());
        assertEquals(3, saved.getValue().getId());
        verify(h.userValidation).validateRightName(" READ ");
    }

    @Test
    void createRightRejectsExistingName() {
        ServiceHarness h = new ServiceHarness();
        when(h.rightRepository.findRightByName("READ")).thenReturn(Optional.of(right(1, "READ")));

        assertThrows(DomainInvariantException.class,
                () -> h.service.createRight(new CreateRightCommand("READ")));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void createRightStopsOnInvalidName() {
        ServiceHarness h = new ServiceHarness();
        doThrow(new ValidationException(Map.of("name", "ungueltig")))
                .when(h.userValidation).validateRightName(any());

        assertThrows(ValidationException.class, () -> h.service.createRight(new CreateRightCommand("")));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void renameRightTrimsNameAndSavesRight() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));

        RightView renamed = h.service.renameRight(new RenameRightCommand(new RightId(1), " NEW "));

        assertEquals("NEW", renamed.name());
        verify(h.guard).require(SecurityAction.RIGHT_UPDATE, h.rootTarget);
        verify(h.rightRepository).save(read);
    }

    @Test
    void renameRightRejectsNameConflict() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        when(h.rightRepository.findRightByName("WRITE")).thenReturn(Optional.of(right(2, "WRITE")));

        assertThrows(DomainInvariantException.class,
                () -> h.service.renameRight(new RenameRightCommand(new RightId(1), "WRITE")));

        assertEquals("READ", read.getName());
        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRightRejectsInvalidName() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        doThrow(new ValidationException(Map.of("name", "invalid")))
                .when(h.userValidation).validateRightName("");

        assertThrows(ValidationException.class,
                () -> h.service.renameRight(new RenameRightCommand(new RightId(1), "")));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRightFailsForUnknownRight() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class,
                () -> h.service.renameRight(new RenameRightCommand(new RightId(1), "READ")));
    }

    @Test
    void renameRightRejectsSystemRight() {
        ServiceHarness h = new ServiceHarness();
        Right systemRight = right(1, "SECURITY_ADMIN");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(systemRight));
        doThrow(new SystemObjectProtectedException(systemRight.getName()))
                .when(h.accessPolicy).assertRightModifiable(systemRight);

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.renameRight(new RenameRightCommand(new RightId(1), "OTHER")));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRightRollsBackWhenSavingFails() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        doThrow(new IllegalStateException("save failed")).when(h.rightRepository).save(read);

        assertThrows(IllegalStateException.class,
                () -> h.service.renameRight(new RenameRightCommand(new RightId(1), "RENAMED")));

        assertEquals("READ", read.getName());
    }

    @Test
    void deleteRightSoftDeletesAndKeepsRoleRelationshipsAndPermissions() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");
        reader.addRight(read);
        User alice = de.oopexpert.security.testsupport.TestFixtures.user(1, "alice");
        Permission permission = de.oopexpert.security.testsupport.TestFixtures.permission(
                1, alice, read, h.rootTarget);
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        when(h.rightRepository.findAllRoles()).thenReturn(List.of(reader));
        when(h.permissionRepository.findAll()).thenReturn(List.of(permission));
        when(h.userRepository.findAllUsers()).thenReturn(List.of(alice));

        h.service.deleteRight(new DeleteRightCommand(new RightId(1)));

        assertTrue(read.isDeleted());
        assertTrue(reader.getContainedRights().contains(read));
        verify(h.administrationPolicy).assertAdministratorRemains(
                h.rootTarget, List.of(alice), List.of(), List.of());
        verify(h.rightRepository).save(read);
        verify(h.permissionRepository, never()).delete(any());
    }

    @Test
    void deleteRightRejectsSystemRight() {
        ServiceHarness h = new ServiceHarness();
        Right systemRight = right(1, "SECURITY_ADMIN");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(systemRight));
        doThrow(new SystemObjectProtectedException(systemRight.getName()))
                .when(h.accessPolicy).assertRightModifiable(systemRight);

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.deleteRight(new DeleteRightCommand(new RightId(1))));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void deleteRightFailsForUnknownRight() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class,
                () -> h.service.deleteRight(new DeleteRightCommand(new RightId(1))));
    }

    @Test
    void deleteRightRollsBackWhenSavingFails() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        doThrow(new IllegalStateException("save failed")).when(h.rightRepository).save(read);

        assertThrows(IllegalStateException.class,
                () -> h.service.deleteRight(new DeleteRightCommand(new RightId(1))));

        assertFalse(read.isDeleted());
    }

    @Test
    void deleteRightStopsBeforeMutationWhenLastAdminWouldBeLost() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertAdministratorRemains(any(), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class,
                () -> h.service.deleteRight(new DeleteRightCommand(new RightId(1))));

        assertFalse(read.isDeleted());
        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRoleTrimsNameAndSavesRole() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));

        RoleView renamed = h.service.renameRole(new RenameRoleCommand(ROLE_ID, " NewReader "));

        assertEquals("NewReader", renamed.name());
        verify(h.guard).require(SecurityAction.ROLE_UPDATE, h.rootTarget);
        verify(h.rightRepository).save(reader);
    }

    @Test
    void renameRoleRejectsNameConflict() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findRoleByName("Writer")).thenReturn(Optional.of(role(2, "Writer")));

        assertThrows(DomainInvariantException.class,
                () -> h.service.renameRole(new RenameRoleCommand(ROLE_ID, "Writer")));

        assertEquals("Reader", reader.getName());
        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRoleRejectsInvalidName() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        doThrow(new ValidationException(Map.of("name", "invalid")))
                .when(h.userValidation).validateRoleName("");

        assertThrows(ValidationException.class,
                () -> h.service.renameRole(new RenameRoleCommand(ROLE_ID, "")));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRoleAllowsSameNameWithoutSaving() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findRoleByName("Reader")).thenReturn(Optional.of(reader));

        assertEquals("Reader", h.service.renameRole(new RenameRoleCommand(ROLE_ID, "Reader")).name());

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRoleRejectsSystemRole() {
        ServiceHarness h = new ServiceHarness();
        Role systemRole = role(1, de.oopexpert.security.domain.model.SecurityDefaults.ADMIN_ROLE_NAME);
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(systemRole));
        doThrow(new SystemObjectProtectedException(systemRole.getName()))
                .when(h.accessPolicy).assertRoleRenamable(systemRole, "Other");

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.renameRole(new RenameRoleCommand(ROLE_ID, "Other")));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void renameRoleRollsBackWhenSavingFails() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        doThrow(new IllegalStateException("save failed")).when(h.rightRepository).save(reader);

        assertThrows(IllegalStateException.class,
                () -> h.service.renameRole(new RenameRoleCommand(ROLE_ID, "Renamed")));

        assertEquals("Reader", reader.getName());
    }

    @Test
    void renameRoleFailsForUnknownRole() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class,
                () -> h.service.renameRole(new RenameRoleCommand(ROLE_ID, "Reader")));
    }

    @Test
    void deleteRoleSoftDeletesAndKeepsAssignmentsAndParentRelationships() {
        ServiceHarness h = new ServiceHarness();
        Role nested = role(1, "Nested");
        Role parent = role(2, "Parent");
        parent.addRight(nested);
        User alice = de.oopexpert.security.testsupport.TestFixtures.user(1, "alice");
        Permission permission = de.oopexpert.security.testsupport.TestFixtures.permission(
                1, alice, parent, h.rootTarget);
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(nested));
        when(h.rightRepository.findAllRoles()).thenReturn(List.of(nested, parent));
        when(h.permissionRepository.findAll()).thenReturn(List.of(permission));
        when(h.userRepository.findAllUsers()).thenReturn(List.of(alice));

        h.service.deleteRole(new DeleteRoleCommand(ROLE_ID));

        assertTrue(nested.isDeleted());
        assertTrue(parent.getContainedRights().contains(nested));
        verify(h.guard).require(SecurityAction.ROLE_DELETE, h.rootTarget);
        verify(h.administrationPolicy).assertAdministratorRemains(
                h.rootTarget, List.of(alice), List.of(), List.of(permission));
        verify(h.rightRepository).save(nested);
        verify(h.permissionRepository, never()).delete(any());
    }

    @Test
    void deleteRoleRejectsSystemRole() {
        ServiceHarness h = new ServiceHarness();
        Role systemRole = role(1, de.oopexpert.security.domain.model.SecurityDefaults.ADMIN_ROLE_NAME);
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(systemRole));
        doThrow(new SystemObjectProtectedException(systemRole.getName()))
                .when(h.accessPolicy).assertRoleDeletable(systemRole);

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.deleteRole(new DeleteRoleCommand(ROLE_ID)));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void deleteRoleFailsForUnknownRole() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class, () -> h.service.deleteRole(new DeleteRoleCommand(ROLE_ID)));
    }

    @Test
    void deleteRoleRollsBackWhenSavingFails() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        doThrow(new IllegalStateException("save failed")).when(h.rightRepository).save(reader);

        assertThrows(IllegalStateException.class,
                () -> h.service.deleteRole(new DeleteRoleCommand(ROLE_ID)));

        assertFalse(reader.isDeleted());
    }

    @Test
    void deleteRoleChecksLastAdminBeforeChangingState() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findAllRoles()).thenReturn(List.of(reader));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertAdministratorRemains(any(), any(), any(), any());

        assertThrows(LastAdminRightRevokeException.class,
                () -> h.service.deleteRole(new DeleteRoleCommand(ROLE_ID)));

        assertFalse(reader.isDeleted());
        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void createRoleSavesTrimmedRole() {
        ServiceHarness h = new ServiceHarness();
        when(h.idGenerator.nextRoleId()).thenReturn(new RoleId(4));

        RoleView created = h.service.createRole(new CreateRoleCommand(" Reader "));

        assertEquals(new RoleId(4), created.id());
        assertEquals("Reader", created.name());
        ArgumentCaptor<Role> saved = ArgumentCaptor.forClass(Role.class);
        verify(h.rightRepository).save(saved.capture());
        assertEquals(4, saved.getValue().getId());
        verify(h.userValidation).validateRoleName(" Reader ");
    }

    @Test
    void createRoleRejectsExistingName() {
        ServiceHarness h = new ServiceHarness();
        when(h.rightRepository.findRoleByName("Reader")).thenReturn(Optional.of(role(1, "Reader")));

        assertThrows(DomainInvariantException.class,
                () -> h.service.createRole(new CreateRoleCommand("Reader")));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void createRoleStopsOnInvalidName() {
        ServiceHarness h = new ServiceHarness();
        doThrow(new ValidationException(Map.of("name", "ungueltig")))
                .when(h.userValidation).validateRoleName(any());

        assertThrows(ValidationException.class, () -> h.service.createRole(new CreateRoleCommand("")));

        verifyNoInteractions(h.rightRepository);
    }

    @Test
    void addRightToRoleAddsRightAndSavesRole() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));

        h.service.addRightToRole(new AddRightToRoleCommand(ROLE_ID, READ_ID));

        assertTrue(reader.getContainedRights().contains(read));
        verify(h.rightRepository).save(reader);
    }

    @Test
    void addRightToRoleRejectsCycleAndDoesNotSave() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        Role parent = role(2, "Parent");
        parent.addRight(reader);
        AuthorityId parentId = parent.getAuthorityId();
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findById(parentId)).thenReturn(Optional.of(parent));

        assertThrows(DomainInvariantException.class,
                () -> h.service.addRightToRole(new AddRightToRoleCommand(ROLE_ID, parentId)));

        assertTrue(reader.getContainedRights().isEmpty());
        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void addRightToRoleFailsForUnknownRole() {
        ServiceHarness h = new ServiceHarness();
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(right(1, "READ")));

        assertThrows(NotFoundException.class,
                () -> h.service.addRightToRole(new AddRightToRoleCommand(ROLE_ID, READ_ID)));
    }

    @Test
    void addRightToRoleFailsForUnknownAuthority() {
        ServiceHarness h = new ServiceHarness();
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(role(1, "Reader")));

        assertThrows(NotFoundException.class,
                () -> h.service.addRightToRole(new AddRightToRoleCommand(ROLE_ID, READ_ID)));

        verify(h.rightRepository, never()).save(any());
    }

    @Test
    void removeRightFromRoleRemovesRightAndSavesRole() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");
        reader.addRight(read);
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findById(READ_ID)).thenReturn(Optional.of(read));

        h.service.removeRightFromRole(new RemoveRightFromRoleCommand(ROLE_ID, READ_ID));

        assertFalse(reader.getContainedRights().contains(read));
        verify(h.rightRepository).save(reader);
    }

    @Test
    void removeRightFromRoleFailsForUnknownRole() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class,
                () -> h.service.removeRightFromRole(new RemoveRightFromRoleCommand(ROLE_ID, READ_ID)));
    }

    @Test
    void getRolesAsMapIsKeyedByNameInRepositoryOrder() {
        ServiceHarness h = new ServiceHarness();
        Role reader = role(1, "Reader");
        Role writer = role(2, "Writer");
        when(h.rightRepository.findAllRoles()).thenReturn(List.of(reader, writer));

        Map<String, RoleView> roles = h.service.getRolesAsMap();

        assertEquals(List.of("Reader", "Writer"), List.copyOf(roles.keySet()));
        assertEquals(new RoleView(new RoleId(1), "Reader", Set.of()), roles.get("Reader"));
        assertEquals(new RoleView(new RoleId(2), "Writer", Set.of()), roles.get("Writer"));
    }

    @Test
    void gettersDelegateToRepository() {
        ServiceHarness h = new ServiceHarness();
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");
        when(h.rightRepository.findRightById(new RightId(1))).thenReturn(Optional.of(read));
        when(h.rightRepository.findRoleById(ROLE_ID)).thenReturn(Optional.of(reader));
        when(h.rightRepository.findAllRights()).thenReturn(List.of(read));
        when(h.rightRepository.findAllRoles()).thenReturn(List.of(reader));

        assertEquals(Optional.of(new RightView(new RightId(1), "READ")), h.service.getRight(new RightId(1)));
        assertEquals(Optional.empty(), h.service.getRight(new RightId(2)));
        assertEquals(Optional.of(new RoleView(ROLE_ID, "Reader", Set.of())), h.service.getRole(ROLE_ID));
        assertEquals(Optional.empty(), h.service.getRole(new RoleId(2)));
        assertEquals(List.of(new RightView(new RightId(1), "READ")), h.service.getRights());
        assertEquals(List.of(new RoleView(ROLE_ID, "Reader", Set.of())), h.service.getRoles());
    }
}
