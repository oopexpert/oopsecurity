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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LastAdminDeleteException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.UserAlreadyExistsException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.view.UserView;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityApplicationServiceUserTest {

    @Test
    void createUserSavesTrimmedUserWithHashedPassword() {
        ServiceHarness h = new ServiceHarness();
        when(h.idGenerator.nextUserId()).thenReturn(new UserId(5));
        when(h.passwordHasher.hash("secret")).thenReturn("hashed");

        UserView created = h.service.createUser(new CreateUserCommand("  alice ", "secret"));

        assertEquals(new UserId(5), created.id());
        assertEquals("alice", created.name());
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(h.userRepository).save(saved.capture());
        assertEquals("hashed", saved.getValue().getPasswordHash());
        verify(h.userValidation).validateUsername("  alice ");
        verify(h.userValidation).validatePassword("secret");
    }

    @Test
    void createUserRejectsExistingUsername() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(user(1, "alice")));

        assertThrows(UserAlreadyExistsException.class,
                () -> h.service.createUser(new CreateUserCommand("alice", "secret")));

        verify(h.userRepository, never()).save(any());
        verifyNoInteractions(h.passwordHasher);
    }

    @Test
    void createUserStopsOnInvalidUsername() {
        ServiceHarness h = new ServiceHarness();
        doThrow(new ValidationException(Map.of("benutzername", "ungueltig")))
                .when(h.userValidation).validateUsername(any());

        assertThrows(ValidationException.class,
                () -> h.service.createUser(new CreateUserCommand("", "secret")));

        verifyNoInteractions(h.userRepository, h.passwordHasher);
    }

    @Test
    void createUserStopsOnInvalidPassword() {
        ServiceHarness h = new ServiceHarness();
        doThrow(new ValidationException(Map.of("passwort", "ungueltig")))
                .when(h.userValidation).validatePassword(any());

        assertThrows(ValidationException.class,
                () -> h.service.createUser(new CreateUserCommand("alice", "x")));

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void createUserRejectsNullCommand() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NullPointerException.class, () -> h.service.createUser(null));
    }

    @Test
    void updateUserRenamesAndKeepsPasswordWhenNoneGiven() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));

        UserView updated = h.service.updateUser(new UpdateUserCommand(new UserId(1), " alicia ", null));

        assertEquals("alicia", updated.name());
        assertEquals("hash-1", alice.getPasswordHash());
        verify(h.passwordHasher, never()).hash(any());
        verify(h.userRepository).save(alice);
    }

    @Test
    void updateUserReplacesPasswordWhenGiven() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));
        when(h.passwordHasher.hash("newsecret")).thenReturn("new-hash");

        h.service.updateUser(new UpdateUserCommand(new UserId(1), "alice", "newsecret"));

        assertEquals("new-hash", alice.getPasswordHash());
        assertTrue(alice.isPasswordChangeRequired());
        verify(h.userValidation).validatePassword("newsecret");
    }

    @Test
    void updateUserAllowsKeepingOwnName() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(alice));

        UserView updated = h.service.updateUser(new UpdateUserCommand(new UserId(1), "alice", null));

        assertEquals("alice", updated.name());
        verify(h.userRepository).save(alice);
    }

    @Test
    void updateUserRejectsNameOfAnotherUser() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));
        when(h.userRepository.findUserByUsername("bob")).thenReturn(Optional.of(user(2, "bob")));

        assertThrows(UserAlreadyExistsException.class,
                () -> h.service.updateUser(new UpdateUserCommand(new UserId(1), "bob", null)));

        assertEquals("alice", alice.getName());
        verify(h.userRepository, never()).save(any());
    }

    @Test
    void updateUserFailsForUnknownUser() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class,
                () -> h.service.updateUser(new UpdateUserCommand(new UserId(1), "alice", null)));
    }

    @Test
    void deleteUserRemovesMembershipsPermissionsAndUser() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        Group team = group(1, "team");
        team.addMember(alice);
        team.addMember(bob);
        Permission alicePermission = permission(1, alice, right(1, "READ"), target(1));
        Permission bobPermission = permission(2, bob, right(1, "READ"), target(1));
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));
        when(h.userRepository.findAllUsers()).thenReturn(List.of(alice, bob));
        when(h.userRepository.findAllGroups()).thenReturn(List.of(team));
        when(h.permissionRepository.findAll()).thenReturn(List.of(alicePermission, bobPermission));

        h.service.deleteUser(new UserId(1));

        assertFalse(team.getMembers().contains(alice));
        assertTrue(team.getMembers().contains(bob));
        verify(h.userRepository).save(team);
        verify(h.permissionRepository).delete(alicePermission);
        verify(h.permissionRepository, never()).delete(bobPermission);
        verify(h.userRepository).delete(alice);
    }

    @Test
    void deleteUserDoesNotTouchGroupsWithoutMembership() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Group other = group(1, "other");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));
        when(h.userRepository.findAllGroups()).thenReturn(List.of(other));

        h.service.deleteUser(new UserId(1));

        verify(h.userRepository, never()).save(any());
        verify(h.userRepository).delete(alice);
    }

    @Test
    void deleteUserChecksLastAdministratorBeforeDeleting() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        Permission adminPermission = permission(1, alice, right(1, "ADMIN"), target(1));
        List<User> users = List.of(alice);
        List<Group> groups = List.of();
        List<Permission> permissions = List.of(adminPermission);
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));
        when(h.userRepository.findAllUsers()).thenReturn(users);
        when(h.userRepository.findAllGroups()).thenReturn(groups);
        when(h.permissionRepository.findAll()).thenReturn(permissions);
        when(h.administrationPolicy.isAdministrator(eq(alice), eq(target(1)), any(), any())).thenReturn(true);
        doThrow(new LastAdminDeleteException()).when(h.administrationPolicy)
                .assertNotLastAdministrator(eq(alice), eq(target(1)), any(), any(), any());

        assertThrows(LastAdminDeleteException.class, () -> h.service.deleteUser(new UserId(1)));

        verify(h.userRepository, never()).delete(any());
        verify(h.permissionRepository, never()).delete(any());
    }

    @Test
    void deleteUserFailsForUnknownUser() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NotFoundException.class, () -> h.service.deleteUser(new UserId(1)));

        verify(h.userRepository, never()).delete(any());
    }

    @Test
    void getUserDelegatesToRepository() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.of(alice));

        assertEquals(Optional.of(new UserView(new UserId(1), "alice", false)), h.service.getUser(new UserId(1)));
        assertEquals(Optional.empty(), h.service.getUser(new UserId(2)));
    }

    @Test
    void getUsersDelegatesToRepository() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findAllUsers()).thenReturn(List.of(user(1, "alice"), user(2, "bob")));

        assertEquals(
                List.of(new UserView(new UserId(1), "alice", false), new UserView(new UserId(2), "bob", false)),
                h.service.getUsers());
    }
}
