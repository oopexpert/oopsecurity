package de.oopexpert.security.adapters.outbound.inmemory;

import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import org.junit.jupiter.api.Test;

class InMemoryUnitOfWorkTest {

    @Test
    void auditEventsShareCommitAndRollbackWithBusinessState() {
        InMemoryAuditEventStore auditEvents = new InMemoryAuditEventStore();
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(
                new InMemorySecurityDatabase(), new InMemorySecuredObjectRegistry(), auditEvents);
        AuditEvent committed = new AuditEvent(1L, "alice", "USER_CREATE", "User#1", AuditEvent.Outcome.SUCCESS);
        AuditEvent rolledBack = new AuditEvent(2L, "alice", "USER_CREATE", "User#2", AuditEvent.Outcome.SUCCESS);

        unitOfWork.execute(() -> unitOfWork.publishAudit(committed));
        assertThrows(IllegalStateException.class, () -> unitOfWork.execute(() -> {
            unitOfWork.publishAudit(rolledBack);
            throw new IllegalStateException("rollback");
        }));

        assertEquals(java.util.List.of(committed), auditEvents.events());
    }

    @Test
    void independentAuditEventSurvivesBusinessRollback() {
        InMemoryAuditEventStore auditEvents = new InMemoryAuditEventStore();
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(
                new InMemorySecurityDatabase(), new InMemorySecuredObjectRegistry(), auditEvents);
        AuditEvent denied = new AuditEvent(1L, "alice", "USER_CREATE", "User#1", AuditEvent.Outcome.DENIED);

        assertThrows(IllegalStateException.class, () -> unitOfWork.execute(() -> {
            unitOfWork.publishAuditIndependently(denied);
            throw new IllegalStateException("rollback");
        }));

        assertEquals(java.util.List.of(denied), auditEvents.events());
    }

    @Test
    void rollbackRestoresSharedEntityStateCollectionsRegistryAndSequences() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository users = new InMemoryUserRepository(database);
        InMemoryRightRepository rights = new InMemoryRightRepository(database);
        InMemoryPermissionRepository permissions = new InMemoryPermissionRepository(database);
        InMemoryIdGenerator ids = new InMemoryIdGenerator(database);
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(database, registry);

        User alice = user(1, "alice");
        alice.setPasswordHash("old-hash");
        Group team = new Group(ids.nextGroupId().value(), "team");
        team.addMember(alice);
        Right read = right(1, "READ");
        Role reader = role(1, "Reader");
        reader.addRight(read);
        Permission permission = permission(1, team, reader, team.securedObjectId());
        users.save(alice);
        users.save(team);
        rights.save(read);
        rights.save(reader);
        permissions.save(permission);
        registry.register(team);

        Group[] transientGroup = new Group[1];
        assertThrows(IllegalStateException.class, () -> unitOfWork.execute(() -> {
            alice.rename("renamed");
            alice.changePassword("new-hash");
            team.removeMember(alice);
            team.markDeleted();
            read.rename("RENAMED_READ");
            read.markDeleted();
            reader.removeRight(read);
            permissions.delete(permission);
            registry.unregister(team.securedObjectId());

            long transientId = ids.nextGroupId().value();
            transientGroup[0] = new Group(transientId, "transient");
            users.save(transientGroup[0]);
            registry.register(transientGroup[0]);
            throw new IllegalStateException("rollback");
        }));

        assertSame(alice, users.findUserById(new de.oopexpert.security.domain.model.ids.UserId(1)).orElseThrow());
        assertEquals("alice", alice.getName());
        assertEquals("old-hash", alice.getPasswordHash());
        assertFalse(alice.isPasswordChangeRequired());
        assertSame(team, users.findGroupById(team.getSubjectId().asGroupId()).orElseThrow());
        assertEquals("team", team.getName());
        assertFalse(team.isDeleted());
        assertTrue(team.getMembers().contains(alice));
        assertSame(read, rights.findRightById(new de.oopexpert.security.domain.model.ids.RightId(1)).orElseThrow());
        assertEquals("READ", read.getName());
        assertFalse(read.isDeleted());
        assertTrue(reader.getContainedRights().contains(read));
        assertSame(permission, permissions.findById(new PermissionId(1)).orElseThrow());
        assertSame(team, registry.resolve(team.securedObjectId()).orElseThrow());
        assertTrue(users.findGroupByName("transient").isEmpty());
        assertTrue(registry.resolve(SecuredObjectId.of(transientGroup[0])).isEmpty());
        assertEquals(2, ids.nextGroupId().value());
    }

    @Test
    void rollbackRestoresGrantableAuthorityConfiguration() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryGrantableAuthorities grantable = new InMemoryGrantableAuthorities(database);
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(database, new InMemorySecuredObjectRegistry());
        RoleId manager = new RoleId(1);
        AuthorityId inspector = AuthorityId.of(new de.oopexpert.security.domain.model.ids.RoleId(2));
        AuthorityId auditor = AuthorityId.of(new de.oopexpert.security.domain.model.ids.RoleId(3));
        grantable.setGrantableAuthorities(manager, "Client", java.util.Set.of(inspector));

        assertThrows(IllegalStateException.class, () -> unitOfWork.execute(() -> {
            grantable.setGrantableAuthorities(manager, "Client", java.util.Set.of(auditor));
            grantable.setGrantableAuthorities(new RoleId(4), "Client", java.util.Set.of());
            throw new IllegalStateException("rollback");
        }));

        assertEquals(java.util.Map.of(manager, java.util.Set.of(inspector)),
                grantable.findGrantableAuthorities("Client"));
    }

    @Test
    void successfulUnitOfWorkCommitsMutations() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository users = new InMemoryUserRepository(database);
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(database, registry);
        Group team = new Group(1, "team");

        unitOfWork.execute(() -> {
            users.save(team);
            registry.register(team);
        });

        assertSame(team, users.findGroupById(new de.oopexpert.security.domain.model.ids.GroupId(1)).orElseThrow());
        assertSame(team, registry.resolve(team.securedObjectId()).orElseThrow());
    }

    @Test
    void nestedUnitOfWorkUsesOuterRollbackBoundary() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository users = new InMemoryUserRepository(database);
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(database, new InMemorySecuredObjectRegistry());
        Group original = new Group(1, "original");
        users.save(original);

        assertThrows(IllegalStateException.class, () -> unitOfWork.execute(() -> {
            unitOfWork.execute(() -> {
                original.rename("nested");
                return null;
            });
            throw new IllegalStateException("outer rollback");
        }));

        assertEquals("original", users.findGroupById(new de.oopexpert.security.domain.model.ids.GroupId(1))
                .orElseThrow().getName());
    }

    @Test
    void caughtNestedFailureStillMarksOuterTransactionRollbackOnly() {
        InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        InMemoryUserRepository users = new InMemoryUserRepository(database);
        InMemoryUnitOfWork unitOfWork = new InMemoryUnitOfWork(database, new InMemorySecuredObjectRegistry());
        Group original = new Group(1, "original");
        users.save(original);

        IllegalStateException rollbackOnly = assertThrows(IllegalStateException.class, () -> unitOfWork.execute(() -> {
            original.rename("outer-change");
            try {
                unitOfWork.execute(() -> {
                    original.rename("inner-change");
                    throw new IllegalArgumentException("inner failure");
                });
            } catch (IllegalArgumentException ignored) {
                // Catching an inner failure must not make the outer transaction committable.
            }
            return "would otherwise commit";
        }));

        assertTrue(rollbackOnly.getMessage().contains("rollback-only"));
        assertEquals("original", users.findGroupById(new de.oopexpert.security.domain.model.ids.GroupId(1))
                .orElseThrow().getName());
    }
}
