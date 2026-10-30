package de.oopexpert.security.domain.service;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.PrivilegeEscalationException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.List;

import org.junit.jupiter.api.Test;

class SecurityAccessPolicyTest {

    private static final SecuredObjectId ROOT = target(1);

    private static SecurityAccessPolicy policy() {
        SubjectHierarchyResolver subjects = new SubjectHierarchyResolver();
        RightHierarchyResolver rights = new RightHierarchyResolver();
        return new SecurityAccessPolicy(
                new AuthorizationPolicy(subjects, rights),
                new AdministrationPolicy(subjects, rights, SecurityDefaults.ADMIN_RIGHT_NAME));
    }

    private static Right actionRight(long id, SecurityAction action) {
        return right(id, action.rightName());
    }

    // ---- isPermitted ----

    @Test
    void permitsActionGrantedDirectlyOnTarget() {
        User alice = user(1, "alice");
        Right create = actionRight(1, SecurityAction.USER_CREATE);

        boolean permitted = policy().isPermitted(
                alice, SecurityAction.USER_CREATE, ROOT, List.of(permission(1, alice, create, ROOT)), List.of());

        assertTrue(permitted);
    }

    @Test
    void permitsActionGrantedThroughNestedRoleAndGroup() {
        User alice = user(1, "alice");
        Group team = group(1, "team");
        team.addMember(alice);
        Role inner = role(1, "Inner");
        Role outer = role(2, "Outer");
        inner.addRight(actionRight(1, SecurityAction.GROUP_CREATE));
        outer.addRight(inner);

        boolean permitted = policy().isPermitted(
                alice, SecurityAction.GROUP_CREATE, ROOT, List.of(permission(1, team, outer, ROOT)), List.of(team));

        assertTrue(permitted);
    }

    @Test
    void deniesOtherActionOtherTargetAndOtherSubject() {
        User alice = user(1, "alice");
        User bob = user(2, "bob");
        List<Permission> permissions = List.of(
                permission(1, alice, actionRight(1, SecurityAction.USER_CREATE), ROOT));
        SecurityAccessPolicy policy = policy();

        assertFalse(policy.isPermitted(alice, SecurityAction.USER_DELETE, ROOT, permissions, List.of()));
        assertFalse(policy.isPermitted(alice, SecurityAction.USER_CREATE, target(2), permissions, List.of()));
        assertFalse(policy.isPermitted(bob, SecurityAction.USER_CREATE, ROOT, permissions, List.of()));
    }

    @Test
    void permitsNothingWithoutPermissions() {
        assertFalse(policy().isPermitted(user(1, "alice"), SecurityAction.USER_READ, ROOT, List.of(), List.of()));
    }

    // ---- Eskalation: Rechte ----

    @Test
    void administratorMayGrantAnyAuthority() {
        User admin = user(1, "admin");
        Right adminRight = right(1, SecurityDefaults.ADMIN_RIGHT_NAME);
        Right foreign = right(2, "FOREIGN");

        assertDoesNotThrow(() -> policy().assertNoEscalation(
                admin,
                foreign,
                target(5),
                ROOT,
                List.of(permission(1, admin, adminRight, ROOT)),
                List.of()));
    }

    @Test
    void nonAdministratorMayGrantOnlyOwnRights() {
        User carol = user(1, "carol");
        Right owned = right(1, "OWNED");
        Right foreign = right(2, "FOREIGN");
        List<Permission> permissions = List.of(permission(1, carol, owned, target(5)));
        SecurityAccessPolicy policy = policy();

        assertDoesNotThrow(() -> policy.assertNoEscalation(carol, owned, target(5), ROOT, permissions, List.of()));
        assertThrows(PrivilegeEscalationException.class,
                () -> policy.assertNoEscalation(carol, foreign, target(5), ROOT, permissions, List.of()));
    }

    @Test
    void ownRightOnOtherTargetDoesNotCount() {
        User carol = user(1, "carol");
        Right owned = right(1, "OWNED");
        List<Permission> permissions = List.of(permission(1, carol, owned, target(5)));

        assertThrows(PrivilegeEscalationException.class,
                () -> policy().assertNoEscalation(carol, owned, target(6), ROOT, permissions, List.of()));
    }

    @Test
    void roleMayBeGrantedWhenAllContainedRightsAreOwnedIndividually() {
        User carol = user(1, "carol");
        Right a = right(1, "A");
        Right b = right(2, "B");
        Role ab = role(1, "AB");
        ab.addRight(a);
        ab.addRight(b);
        List<Permission> permissions = List.of(permission(1, carol, a, ROOT), permission(2, carol, b, ROOT));
        SecurityAccessPolicy policy = policy();

        assertDoesNotThrow(() -> policy.assertNoEscalation(carol, ab, ROOT, ROOT, permissions, List.of()));
        assertThrows(PrivilegeEscalationException.class, () -> policy.assertNoEscalation(
                carol, ab, ROOT, ROOT, List.of(permission(1, carol, a, ROOT)), List.of()));
    }

    // ---- Eskalation: Mitgliedschaft ----

    @Test
    void membershipInGroupWithoutPermissionsIsAllowed() {
        User maintainer = user(1, "maintainer");
        Group harmless = group(1, "harmless");

        assertDoesNotThrow(() -> policy().assertNoEscalationForMembership(
                maintainer, harmless, ROOT, List.of(), List.of(harmless)));
    }

    @Test
    void membershipInGroupWithForeignPermissionIsRejected() {
        User maintainer = user(1, "maintainer");
        Group privileged = group(1, "privileged");
        List<Permission> permissions = List.of(permission(1, privileged, right(1, "SECRET"), ROOT));

        assertThrows(PrivilegeEscalationException.class, () -> policy().assertNoEscalationForMembership(
                maintainer, privileged, ROOT, permissions, List.of(privileged)));
    }

    @Test
    void membershipChecksPermissionsOfParentGroupsToo() {
        User maintainer = user(1, "maintainer");
        Group child = group(1, "child");
        Group parent = group(2, "parent");
        parent.addMember(child);
        List<Permission> permissions = List.of(permission(1, parent, right(1, "SECRET"), ROOT));

        assertThrows(PrivilegeEscalationException.class, () -> policy().assertNoEscalationForMembership(
                maintainer, child, ROOT, permissions, List.of(child, parent)));
    }

    @Test
    void administratorMayChangeAnyMembership() {
        User admin = user(1, "admin");
        Group privileged = group(1, "privileged");
        List<Permission> permissions = List.of(
                permission(1, admin, right(1, SecurityDefaults.ADMIN_RIGHT_NAME), ROOT),
                permission(2, privileged, right(2, "SECRET"), ROOT));

        assertDoesNotThrow(() -> policy().assertNoEscalationForMembership(
                admin, privileged, ROOT, permissions, List.of(privileged)));
    }

    // ---- Eskalation: Rollenaenderung ----

    @Test
    void roleChangeIsAllowedWhenRoleIsNotAssigned() {
        User carol = user(1, "carol");
        Role unused = role(1, "Unused");

        assertDoesNotThrow(() -> policy().assertNoEscalationForRoleChange(
                carol, unused, right(1, "SECRET"), ROOT, List.of(), List.of()));
    }

    @Test
    void roleChangeIsRejectedWhenAddedRightIsNotOwnedOnAssignedTarget() {
        User carol = user(1, "carol");
        User dave = user(2, "dave");
        Role shared = role(1, "Shared");
        Right secret = right(1, "SECRET");
        List<Permission> permissions = List.of(permission(1, dave, shared, target(7)));

        assertThrows(PrivilegeEscalationException.class, () -> policy().assertNoEscalationForRoleChange(
                carol, shared, secret, ROOT, permissions, List.of()));
    }

    @Test
    void roleChangeIsAllowedWhenAddedRightIsOwnedOnAssignedTarget() {
        User carol = user(1, "carol");
        User dave = user(2, "dave");
        Role shared = role(1, "Shared");
        Right secret = right(1, "SECRET");
        List<Permission> permissions = List.of(
                permission(1, dave, shared, target(7)),
                permission(2, carol, secret, target(7)));

        assertDoesNotThrow(() -> policy().assertNoEscalationForRoleChange(
                carol, shared, secret, ROOT, permissions, List.of()));
    }

    // ---- Systemobjekte ----

    @Test
    void systemRolesAreNotModifiable() {
        SecurityAccessPolicy policy = policy();

        assertThrows(SystemObjectProtectedException.class,
                () -> policy.assertRoleModifiable(role(1, SecurityDefaults.ADMIN_ROLE_NAME)));
        assertThrows(SystemObjectProtectedException.class,
                () -> policy.assertRoleModifiable(role(2, SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME)));
        assertDoesNotThrow(() -> policy.assertRoleModifiable(role(3, "Custom")));
    }

    @Test
    void systemRolesAreNotRenamableOrDeletable() {
        SecurityAccessPolicy policy = policy();
        Role admin = role(1, SecurityDefaults.ADMIN_ROLE_NAME);
        Role maintainer = role(2, SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);

        assertThrows(SystemObjectProtectedException.class, () -> policy.assertRoleRenamable(admin, "Admin2"));
        assertThrows(SystemObjectProtectedException.class, () -> policy.assertRoleRenamable(maintainer, "GM2"));
        assertThrows(SystemObjectProtectedException.class, () -> policy.assertRoleDeletable(admin));
        assertThrows(SystemObjectProtectedException.class, () -> policy.assertRoleDeletable(maintainer));
        assertDoesNotThrow(() -> policy.assertRoleRenamable(role(3, "Custom"), "Renamed"));
        assertDoesNotThrow(() -> policy.assertRoleDeletable(role(4, "Custom")));
    }

    @Test
    void seedAdminCannotBeDeletedOrRenamed() {
        SecurityAccessPolicy policy = policy();
        User seed = user(1, SecurityDefaults.ADMIN_USERNAME);
        User alice = user(2, "alice");

        assertThrows(SystemObjectProtectedException.class, () -> policy.assertUserDeletable(seed));
        assertThrows(SystemObjectProtectedException.class, () -> policy.assertUserRenamable(seed, "other"));
        assertDoesNotThrow(() -> policy.assertUserRenamable(seed, SecurityDefaults.ADMIN_USERNAME));
        assertDoesNotThrow(() -> policy.assertUserDeletable(alice));
        assertDoesNotThrow(() -> policy.assertUserRenamable(alice, "alicia"));
    }
}
