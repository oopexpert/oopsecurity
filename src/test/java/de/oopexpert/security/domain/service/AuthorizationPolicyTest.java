package de.oopexpert.security.domain.service;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class AuthorizationPolicyTest {

    private static AuthorizationPolicy policy(
            SubjectHierarchyResolver subjects,
            RightHierarchyResolver rights) {
        return new AuthorizationPolicy(subjects, rights);
    }

    @Test
    void permitsWhenSubjectTargetAndRightMatch() {
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));
        when(rights.effectiveRights(read)).thenReturn(Set.<AbstractRight>of(read));

        boolean permitted = policy(subjects, rights).isPermitted(
                alice, read, target(1),
                List.of(permission(1, alice, read, target(1))),
                List.of());

        assertTrue(permitted);
    }

    @Test
    void permitsViaEffectiveSubjectFromGroup() {
        User alice = user(1, "alice");
        Group team = group(1, "team");
        Right read = right(1, "READ");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice, team));
        when(rights.effectiveRights(read)).thenReturn(Set.<AbstractRight>of(read));

        boolean permitted = policy(subjects, rights).isPermitted(
                alice, read, target(1),
                List.of(permission(1, team, read, target(1))),
                List.of(team));

        assertTrue(permitted);
    }

    @Test
    void permitsViaRoleContainingRequestedRight() {
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));
        when(rights.effectiveRights(reader)).thenReturn(Set.<AbstractRight>of(reader, read));

        boolean permitted = policy(subjects, rights).isPermitted(
                alice, read, target(1),
                List.of(permission(1, alice, reader, target(1))),
                List.of());

        assertTrue(permitted);
    }

    @Test
    void deniesForDifferentTarget() {
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));
        when(rights.effectiveRights(read)).thenReturn(Set.<AbstractRight>of(read));

        boolean permitted = policy(subjects, rights).isPermitted(
                alice, read, target(2),
                List.of(permission(1, alice, read, target(1))),
                List.of());

        assertFalse(permitted);
    }

    @Test
    void deniesForSubjectOutsideEffectiveSubjects() {
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        Right read = right(1, "READ");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));
        when(rights.effectiveRights(read)).thenReturn(Set.<AbstractRight>of(read));

        boolean permitted = policy(subjects, rights).isPermitted(
                alice, read, target(1),
                List.of(permission(1, bob, read, target(1))),
                List.of());

        assertFalse(permitted);
    }

    @Test
    void deniesWhenRequestedRightIsNotEffective() {
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        Right write = right(2, "WRITE");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));
        when(rights.effectiveRights(write)).thenReturn(Set.<AbstractRight>of(write));

        boolean permitted = policy(subjects, rights).isPermitted(
                alice, read, target(1),
                List.of(permission(1, alice, write, target(1))),
                List.of());

        assertFalse(permitted);
    }

    @Test
    void deniesWithoutPermissions() {
        User alice = user(1, "alice");
        SubjectHierarchyResolver subjects = mock(SubjectHierarchyResolver.class);
        RightHierarchyResolver rights = mock(RightHierarchyResolver.class);
        when(subjects.effectiveSubjects(any(), any())).thenReturn(Set.<AbstractUser>of(alice));

        assertFalse(policy(subjects, rights).isPermitted(
                alice, right(1, "READ"), target(1), List.of(), List.of()));
    }

    @Test
    void rejectsNullArguments() {
        AuthorizationPolicy policy = policy(
                mock(SubjectHierarchyResolver.class),
                mock(RightHierarchyResolver.class));
        User alice = user(1, "alice");
        Right read = right(1, "READ");

        assertThrows(NullPointerException.class,
                () -> policy.isPermitted(null, read, target(1), List.of(), List.of()));
        assertThrows(NullPointerException.class,
                () -> policy.isPermitted(alice, null, target(1), List.of(), List.of()));
        assertThrows(NullPointerException.class,
                () -> policy.isPermitted(alice, read, null, List.of(), List.of()));
        assertThrows(NullPointerException.class,
                () -> policy.isPermitted(alice, read, target(1), null, List.of()));
        assertThrows(NullPointerException.class,
                () -> policy.isPermitted(alice, read, target(1), List.of(), null));
    }

    @Test
    void constructorRejectsNullResolvers() {
        assertThrows(NullPointerException.class,
                () -> new AuthorizationPolicy(null, mock(RightHierarchyResolver.class)));
        assertThrows(NullPointerException.class,
                () -> new AuthorizationPolicy(mock(SubjectHierarchyResolver.class), null));
    }
}
