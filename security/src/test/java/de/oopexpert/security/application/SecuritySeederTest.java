package de.oopexpert.security.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.oopexpert.security.adapters.outbound.inmemory.InMemoryIdGenerator;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryPermissionRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryRightRepository;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecuredObjectRegistry;
import de.oopexpert.security.adapters.outbound.inmemory.InMemorySecurityDatabase;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUnitOfWork;
import de.oopexpert.security.adapters.outbound.inmemory.InMemoryUserRepository;
import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecurityRights;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.AuthorityType;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.function.Supplier;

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
        Set<String> expected = SecurityRights.groupMaintainerActions().stream()
                .map(SecurityAction::rightName)
                .collect(Collectors.toSet());

        assertEquals(expected, containedRightNames(maintainer));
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
        for (SecurityAction action : SecurityAction.values()) {
            assertTrue(containsEffective(admin, action.rightName()), action.name());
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
        assertEquals(Set.of(h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME).getAuthorityId()),
                h.allowedAuthoritiesByType.get(ROOT.typeId()));
    }

    @Test
    void bootstrapAddsAdministratorRoleToRootTypeWithoutOtherSeededAuthorities() {
        SeederHarness h = new SeederHarness();

        h.seeder.seed(ROOT, "initial-password");

        assertEquals(Set.of(h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME).getAuthorityId()),
                h.allowedAuthoritiesByType.get(ROOT.typeId()));
        assertFalse(h.allowedAuthoritiesByType.get(ROOT.typeId())
                .contains(h.rightsByName.get(SecurityDefaults.ADMIN_RIGHT_NAME).getAuthorityId()));
    }

    @Test
    void preservesExistingRootAuthoritiesAndAddsAdministratorWhenMissing() {
        SeederHarness h = new SeederHarness();
        AuthorityId existing = new AuthorityId(AuthorityType.ROLE, 77);
        h.setAllowedAuthorities(ROOT.typeId(), Set.of(existing));

        h.seeder.seed(ROOT, "initial-password");

        assertEquals(Set.of(existing, h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME).getAuthorityId()),
                h.allowedAuthoritiesByType.get(ROOT.typeId()));
    }

    @Test
    void doesNotWriteRootAuthoritiesWhenAdministratorIsAlreadyAllowed() {
        SeederHarness h = new SeederHarness();
        h.seeder.seed(ROOT, "initial-password");
        Set<AuthorityId> configured = new LinkedHashSet<>(h.allowedAuthoritiesByType.get(ROOT.typeId()));
        configured.add(new AuthorityId(AuthorityType.ROLE, 77));
        h.setAllowedAuthorities(ROOT.typeId(), configured);
        int writesBeforeReseed = h.allowedAuthorityWrites;

        h.seeder.seed(ROOT, null);
        h.seeder.seed(ROOT, null);

        assertEquals(configured, h.allowedAuthoritiesByType.get(ROOT.typeId()));
        assertEquals(writesBeforeReseed, h.allowedAuthorityWrites);
    }

    @Test
    void keepsOtherTypeAllowancesAndDoesNotRestoreRemovedRootAuthorities() {
        SeederHarness h = new SeederHarness();
        AuthorityId existing = new AuthorityId(AuthorityType.ROLE, 77);
        h.setAllowedAuthorities("example.Client", Set.of(existing));
        h.setAllowedAuthorities(ROOT.typeId(), Set.of(existing));

        h.seeder.seed(ROOT, "initial-password");
        h.setAllowedAuthorities(ROOT.typeId(),
                Set.of(h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME).getAuthorityId()));
        h.seeder.seed(ROOT, null);

        assertEquals(Set.of(existing), h.allowedAuthoritiesByType.get("example.Client"));
        assertEquals(Set.of(h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME).getAuthorityId()),
                h.allowedAuthoritiesByType.get(ROOT.typeId()));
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
    void restoresMissingGroupMaintainerActionOnSecondSeed() {
        SeederHarness h = new SeederHarness();
        h.seeder.seed(ROOT, "initial-password");
        Role admin = h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME);
        admin.removeRight(h.rightsByName.get(SecurityAction.GROUP_DELETE.rightName()));

        h.seeder.seed(ROOT, null);

        assertTrue(contains(admin, SecurityAction.GROUP_DELETE.rightName()));
    }

    @Test
    void restoresNewGrantableAuthorityActionsOnExistingAdministratorRole() {
        SeederHarness h = new SeederHarness();
        h.seeder.seed(ROOT, "initial-password");
        Role admin = h.rolesByName.get(SecurityDefaults.ADMIN_ROLE_NAME);
        admin.removeRight(h.rightsByName.get(SecurityAction.GRANTABLE_AUTHORITIES_READ.rightName()));
        admin.removeRight(h.rightsByName.get(SecurityAction.GRANTABLE_AUTHORITIES_SET.rightName()));
        admin.removeRight(h.rightsByName.get(SecurityAction.GRANTABLE_AUTHORITIES_CLEAR.rightName()));

        h.seeder.seed(ROOT, null);

        assertTrue(contains(admin, SecurityAction.GRANTABLE_AUTHORITIES_READ.rightName()));
        assertTrue(contains(admin, SecurityAction.GRANTABLE_AUTHORITIES_SET.rightName()));
        assertTrue(contains(admin, SecurityAction.GRANTABLE_AUTHORITIES_CLEAR.rightName()));
    }

    @Test
    void removesGroupManagementActionsFromExistingGroupMaintainerRole() {
        SeederHarness h = new SeederHarness();
        h.seeder.seed(ROOT, "initial-password");
        Role maintainer = h.rolesByName.get(SecurityDefaults.GROUP_MAINTAINER_ROLE_NAME);
        maintainer.addRight(h.rightsByName.get(SecurityAction.GROUP_CREATE.rightName()));
        maintainer.addRight(h.rightsByName.get(SecurityAction.GROUP_UPDATE.rightName()));
        maintainer.addRight(h.rightsByName.get(SecurityAction.GROUP_DELETE.rightName()));

        h.seeder.seed(ROOT, null);

        assertFalse(contains(maintainer, SecurityAction.GROUP_CREATE.rightName()));
        assertFalse(contains(maintainer, SecurityAction.GROUP_UPDATE.rightName()));
        assertFalse(contains(maintainer, SecurityAction.GROUP_DELETE.rightName()));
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

    @Test
    void seederRollsBackAllChangesWhenFinalPermissionWriteFails() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository users = new InMemoryUserRepository(database);
        InMemoryRightRepository rights = new InMemoryRightRepository(database);
        InMemoryPermissionRepository permissionDelegate = new InMemoryPermissionRepository(database);
        PasswordHasherPort hasher = mock(PasswordHasherPort.class);
        IdGeneratorPort ids = new InMemoryIdGenerator(database);
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(
                database,
                new InMemorySecuredObjectRegistry(),
                new de.oopexpert.security.adapters.outbound.inmemory.InMemoryAuditEventStore());
        when(hasher.hash("initial-password")).thenReturn("test-hash");
        PermissionRepositoryPort failingPermissions = new PermissionRepositoryPort() {
            @Override
            public Optional<Permission> findById(PermissionId permissionId) {
                return permissionDelegate.findById(permissionId);
            }

            @Override
            public Optional<Permission> findByTriple(
                    AbstractUser subject,
                    AbstractRight authority,
                    SecuredObjectId target) {
                return permissionDelegate.findByTriple(subject, authority, target);
            }

            @Override
            public List<Permission> findBySubject(AbstractUser subject) {
                return permissionDelegate.findBySubject(subject);
            }

            @Override
            public List<Permission> findAll() {
                return permissionDelegate.findAll();
            }

            @Override
            public Permission save(Permission permission) {
                throw new IllegalStateException("injected seed permission failure");
            }

            @Override
            public void delete(Permission permission) {
                permissionDelegate.delete(permission);
            }
        };
        SecuritySeeder seeder = new SecuritySeeder(
                users, rights, failingPermissions, hasher, ids, unitOfWork, mock(AllowedAuthoritiesPort.class));

        assertThrows(IllegalStateException.class, () -> seeder.seed(ROOT, "initial-password"));

        assertTrue(users.findAllUsers().isEmpty());
        assertTrue(users.findAllGroups().isEmpty());
        assertTrue(rights.findAllRights().isEmpty());
        assertTrue(rights.findAllRoles().isEmpty());
        assertTrue(permissionDelegate.findAll().isEmpty());
        assertEquals(new RightId(1), ids.nextRightId());
        assertEquals(new RoleId(1), ids.nextRoleId());
        assertEquals(new UserId(1), ids.nextUserId());
    }

    private static boolean contains(Role role, String rightName) {
        return role.getContainedRights().stream().anyMatch(right -> right.getName().equals(rightName));
    }

    private static boolean containsEffective(Role role, String rightName) {
        if (contains(role, rightName)) {
            return true;
        }
        return role.getContainedRights().stream()
                .filter(Role.class::isInstance)
                .map(Role.class::cast)
                .anyMatch(containedRole -> containsEffective(containedRole, rightName));
    }

    private static Set<String> containedRightNames(Role role) {
        Set<String> names = new HashSet<>();
        role.getContainedRights().forEach(right -> names.add(right.getName()));
        return names;
    }

    /** In-memory behaviour for the ports, created fresh for every test. */
    private static final class SeederHarness {

        final Map<String, Right> rightsByName = new HashMap<>();
        final Map<String, Role> rolesByName = new HashMap<>();
        final Map<String, User> usersByName = new HashMap<>();
        final List<Permission> savedPermissions = new ArrayList<>();
        final Map<String, Set<AuthorityId>> allowedAuthoritiesByType = new HashMap<>();
        int allowedAuthorityWrites;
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

            UnitOfWorkPort unitOfWork = new UnitOfWorkPort() {
                @Override
                public <T> T execute(Supplier<T> work) {
                    return work.get();
                }

                @Override
                public boolean isActive() {
                    return false;
                }

                @Override
                public void publishAudit(de.oopexpert.security.domain.model.AuditEvent event) {
                }

                @Override
                public void publishAuditIndependently(de.oopexpert.security.domain.model.AuditEvent event) {
                }
            };
            AllowedAuthoritiesPort allowedPort = mock(AllowedAuthoritiesPort.class);
            when(allowedPort.findAllowedAuthorities(any())).thenAnswer(call -> {
                String typeId = call.getArgument(0);
                return Set.copyOf(allowedAuthoritiesByType.getOrDefault(typeId, Set.of()));
            });
            doAnswer(call -> {
                String typeId = call.getArgument(0);
                @SuppressWarnings("unchecked")
                Set<AuthorityId> authorities = call.getArgument(1);
                allowedAuthoritiesByType.put(typeId, Set.copyOf(authorities));
                allowedAuthorityWrites++;
                return null;
            }).when(allowedPort).setAllowedAuthorities(any(), any());
            this.seeder = new SecuritySeeder(users, rights, permissions, hasher, ids, unitOfWork, allowedPort);
        }

        void setAllowedAuthorities(String typeId, Set<AuthorityId> authorities) {
            allowedAuthoritiesByType.put(typeId, Set.copyOf(authorities));
        }
    }
}
