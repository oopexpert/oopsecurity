package de.oopexpert.security.domain.service;

import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LastAdminDeleteException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class AdministrationPolicyTest {

    private static final String ADMIN = "ADMIN";

    /** Subjects resolve to themselves, rights resolve to themselves. */
    private static AdministrationPolicy identityPolicy() {
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenAnswer(invocation -> {
            AbstractUser subject = invocation.getArgument(0);
            return Set.of(subject);
        });
        when(rights.effectiveRights(any())).thenAnswer(invocation -> {
            AbstractRight authority = invocation.getArgument(0);
            return Set.of(authority);
        });
        return new AdministrationPolicy(subjects, rights, ADMIN);
    }

    @Test
    void isAdministratorWhenAdminRightIsGrantedOnTarget() {
        User alice = user(1, "alice");
        List<Permission> permissions = List.of(permission(1, alice, right(1, ADMIN), target(1)));

        assertTrue(identityPolicy().isAdministrator(alice, target(1), permissions, List.of()));
    }

    @Test
    void isNotAdministratorForNonAdminRight() {
        User alice = user(1, "alice");
        List<Permission> permissions = List.of(permission(1, alice, right(1, "READ"), target(1)));

        assertFalse(identityPolicy().isAdministrator(alice, target(1), permissions, List.of()));
    }

    @Test
    void isNotAdministratorOnOtherTarget() {
        User alice = user(1, "alice");
        List<Permission> permissions = List.of(permission(1, alice, right(1, ADMIN), target(1)));

        assertFalse(identityPolicy().isAdministrator(alice, target(2), permissions, List.of()));
    }

    @Test
    void isNotAdministratorWhenPermissionBelongsToOtherSubject() {
        List<Permission> permissions = List.of(
                permission(1, user(2, "bob"), right(1, ADMIN), target(1)));

        assertFalse(identityPolicy().isAdministrator(user(1, "alice"), target(1), permissions, List.of()));
    }

    @Test
    void isAdministratorViaEffectiveRightsOfRole() {
        User alice = user(1, "alice");
        Right adminRight = right(1, ADMIN);
        Right container = right(2, "CONTAINER");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));
        when(rights.effectiveRights(container)).thenReturn(Set.<AbstractRight>of(container, adminRight));
        AdministrationPolicy policy = new AdministrationPolicy(subjects, rights, ADMIN);

        assertTrue(policy.isAdministrator(
                alice, target(1),
                List.of(permission(1, alice, container, target(1))),
                List.of()));
    }

    @Test
    void assertNotLastAdministratorPassesForNonAdministrator() {
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        List<Permission> permissions = List.of(permission(1, bob, right(1, ADMIN), target(1)));

        assertDoesNotThrow(() -> identityPolicy().assertNotLastAdministrator(
                alice, target(1), List.of(alice, bob), List.of(), permissions));
    }

    @Test
    void assertNotLastAdministratorFailsForSoleAdministrator() {
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        List<Permission> permissions = List.of(permission(1, alice, right(1, ADMIN), target(1)));
        AdministrationPolicy policy = identityPolicy();

        assertThrows(LastAdminDeleteException.class, () -> policy.assertNotLastAdministrator(
                alice, target(1), List.of(alice, bob), List.of(), permissions));
    }

    @Test
    void assertNotLastAdministratorPassesWhenAnotherAdministratorExists() {
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        List<Permission> permissions = List.of(
                permission(1, alice, right(1, ADMIN), target(1)),
                permission(2, bob, right(1, ADMIN), target(1)));

        assertDoesNotThrow(() -> identityPolicy().assertNotLastAdministrator(
                alice, target(1), List.of(alice, bob), List.of(), permissions));
    }

    @Test
    void assertCanRevokePassesForNonAdminPermission() {
        User alice = user(1, "alice");
        Permission read = permission(1, alice, right(1, "READ"), target(1));

        assertDoesNotThrow(() -> identityPolicy().assertCanRevoke(
                read, List.of(alice), List.of(), List.of(read)));
    }

    @Test
    void assertCanRevokeFailsWhenNoAdministratorRemains() {
        User alice = user(1, "alice");
        Permission admin = permission(1, alice, right(1, ADMIN), target(1));
        AdministrationPolicy policy = identityPolicy();

        assertThrows(LastAdminRightRevokeException.class, () -> policy.assertCanRevoke(
                admin, List.of(alice), List.of(), List.of(admin)));
    }

    @Test
    void assertCanRevokePassesWhenAnotherAdministratorRemains() {
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        Permission aliceAdmin = permission(1, alice, right(1, ADMIN), target(1));
        Permission bobAdmin = permission(2, bob, right(1, ADMIN), target(1));

        assertDoesNotThrow(() -> identityPolicy().assertCanRevoke(
                aliceAdmin, List.of(alice, bob), List.of(), List.of(aliceAdmin, bobAdmin)));
    }

    @Test
    void constructorRejectsNullArguments() {
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);

        assertThrows(NullPointerException.class, () -> new AdministrationPolicy(null, rights, ADMIN));
        assertThrows(NullPointerException.class, () -> new AdministrationPolicy(subjects, null, ADMIN));
        assertThrows(NullPointerException.class, () -> new AdministrationPolicy(subjects, rights, null));
    }
}
