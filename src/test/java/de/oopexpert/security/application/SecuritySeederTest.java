package de.oopexpert.security.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecurityRights;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class SecuritySeederTest {

    private static final SecuredObjectId ROOT = new SecuredObjectId(1, "test.Root");

    @Test
    void createsAllSystemRightsAndRoles() {
        SeederHarness h = new SeederHarness();

        h.seeder.seed(ROOT, "initial-password");

        assertEquals(SecurityRights.systemRightNames(), h.rightsByName.keySet());
        assertTrue(h.rolesByName.containsKey(SecurityDefaults.ADMIN_ROLE_NAME));
        assertTrue(h.rolesByName.containsKey(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME));
    }

    @Test
    void groupMaintainerRoleContainsOnlyGroupActions() {
        SeederHarness h = new SeederHarness();

        h.seeder.seed(ROOT, "initial-password");

        Role maintainer = h.rolesByName.get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        assertEquals(SecurityRights.groupMaintainerActions().size(), maintainer.getContainedRights().size());
        for (SecurityAction action : SecurityRights.groupMaintainerActions()) {
            assertTrue(contains(maintainer, action.rightName()), action.name());
        }
        assertFalse(contains(maintainer, SecurityAction.USER_CREATE.rightName()));
        assertFalse(contains(maintainer, SecurityDefaults.ADMIN_RIGHT_NAME));
    }

    @Test
    void administratorRoleComposesMarkerGroupMaintainerAndAllOtherActions() {
        SeederHarness h = new SeederHarness();

        h.seeder.seed(ROOT, "initial-password");

        Role admin = h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME);
        Role maintainer = h.rolesByName.get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        assertTrue(admin.getContainedRights().contains(maintainer));
        assertTrue(contains(admin, SecurityDefaults.ADMIN_RIGHT_NAME));
        for (SecurityAction action : SecurityRights.administratorDirectActions()) {
            assertTrue(contains(admin, action.rightName()), action.name());
        }
    }

    @Test
    void createsAdminUserRequiringPasswordChangeAndPermission() {
        SeederHarness h = new SeederHarness();

        boolean created = h.seeder.seed(ROOT, "initial-password");

        assertTrue(created);
        User admin = h.usersByName.get(SecurityDefaults.ADMIN_USERNAME);
        assertEquals("hash:initial-password", admin.getPasswordHash());
        assertTrue(admin.isPasswordChangeRequired());
        assertEquals(1, h.savedPermissions.size());
        Permission permission = h.savedPermissions.get(0);
        assertEquals(admin, permission.getSubject());
        assertEquals(h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME), permission.getAuthority());
        assertEquals(ROOT, permission.getTarget());
    }

    @Test
    void isIdempotentAndDoesNotNeedPasswordOnSecondRun() {
        SeederHarness h = new SeederHarness();
        h.seeder.seed(ROOT, "initial-password");
        int rights = h.rightsByName.size();
        int roles = h.rolesByName.size();

        boolean createdAgain = h.seeder.seed(ROOT, null);

        assertFalse(createdAgain);
        assertEquals(rights, h.rightsByName.size());
        assertEquals(roles, h.rolesByName.size());
        assertEquals(1, h.usersByName.size());
        assertEquals(1, h.savedPermissions.size());
    }

    @Test
    void restoresMissingRightInSystemRole() {
        SeederHarness h = new SeederHarness();
        h.seeder.seed(ROOT, "initial-password");
        Role admin = h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME);
        admin.removeRight(h.rightsByName.get(SecurityAction.USER_CREATE.rightName()));

        h.seeder.seed(ROOT, null);

        assertTrue(contains(admin, SecurityAction.USER_CREATE.rightName()));
    }

    @Test
    void rejectsBlankPasswordWhenAdminMustBeCreated() {
        SeederHarness h = new SeederHarness();

        assertThrows(IllegalArgumentException.class, () -> h.seeder.seed(ROOT, " "));
        assertThrows(IllegalArgumentException.class, () -> h.seeder.seed(ROOT, null));
    }

    @Test
    void rejectsNullRootTarget() {
        SeederHarness h = new SeederHarness();

        assertThrows(NullPointerException.class, () -> h.seeder.seed(null, "initial-password"));
    }

    private static boolean contains(Role role, String rightName) {
        return role.getContainedRights().stream().anyMatch(right -> right.getName().equals(rightName));
    }

    /** In-memory behaviour for the ports, created fresh for every test. */
    private static final class SeederHarness {

        final Map<String, Right> rightsByName = new HashMap<>();
        final Map<String, Role> rolesByName = new HashMap<>();
        final Map<String, User> usersByName = new HashMap<>();
        final List<Permission> savedPermissions = new ArrayList<>();
        final SecuritySeeder seeder;

        SeederHarness() {
            AtomicLong sequence = new AtomicLong();
            UserRepositoryPort users = mock(UserRepositoryPort.class);
            RightRepositoryPort rights = mock(RightRepositoryPort.class);
            PermissionRepositoryPort permissions = mock(PermissionRepositoryPort.class);
            PasswordHasherPort hasher = mock(PasswordHasherPort.class);
            IdGeneratorPort ids = mock(IdGeneratorPort.class);

            when(ids.nextRightId()).thenAnswer(call -> new RightId(sequence.incrementAndGet()));
            when(ids.nextRoleId()).thenAnswer(call -> new RoleId(sequence.incrementAndGet()));
            when(ids.nextUserId()).thenAnswer(call -> new UserId(sequence.incrementAndGet()));
            when(ids.nextGroupId()).thenAnswer(call -> new GroupId(sequence.incrementAndGet()));
            when(ids.nextPermissionId()).thenAnswer(call -> new PermissionId(sequence.incrementAndGet()));
            when(hasher.hash(any())).thenAnswer(call -> {
                String raw = call.getArgument(0);
                return "hash:" + raw;
            });

            when(rights.findRightByName(any())).thenAnswer(call -> {
                String name = call.getArgument(0);
                return Optional.ofNullable(rightsByName.get(name));
            });
            when(rights.findRoleByName(any())).thenAnswer(call -> {
                String name = call.getArgument(0);
                return Optional.ofNullable(rolesByName.get(name));
            });
            doAnswer(call -> {
                AbstractRight authority = call.getArgument(0);
                if (authority instanceof Right right) {
                    rightsByName.put(right.getName(), right);
                } else if (authority instanceof Role role) {
                    rolesByName.put(role.getName(), role);
                }
                return null;
            }).when(rights).save(any());

            when(users.findUserByUsername(any())).thenAnswer(call -> {
                String name = call.getArgument(0);
                return Optional.ofNullable(usersByName.get(name));
            });
            doAnswer(call -> {
                AbstractUser subject = call.getArgument(0);
                if (subject instanceof User user) {
                    usersByName.put(user.getName(), user);
                }
                return null;
            }).when(users).save(any());

            when(permissions.findByTriple(any(), any(), any())).thenAnswer(call -> {
                AbstractUser subject = call.getArgument(0);
                AbstractRight authority = call.getArgument(1);
                SecuredObjectId target = call.getArgument(2);
                return savedPermissions.stream()
                        .filter(permission -> permission.getSubject().equals(subject)
                                && permission.getAuthority().equals(authority)
                                && permission.getTarget().equals(target))
                        .findFirst();
            });
            when(permissions.save(any())).thenAnswer(call -> {
                Permission permission = call.getArgument(0);
                savedPermissions.add(permission);
                return permission;
            });

            this.seeder = new SecuritySeeder(users, rights, permissions, hasher, ids);
        }
    }
}
