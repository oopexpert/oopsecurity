package de.oopexpert.security.adapters.outbound.inmemory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.UserId;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class InMemorySupportAdaptersTest {

    @Test
    void idGeneratorCountsUpPerKind() {
        InMemoryIdGenerator generator = new InMemoryIdGenerator(new InMemorySecurityDatabase());

        assertEquals(new UserId(1), generator.nextUserId());
        assertEquals(new UserId(2), generator.nextUserId());
        assertEquals(new GroupId(1), generator.nextGroupId());
        assertEquals(new RightId(1), generator.nextRightId());
        assertEquals(new RoleId(1), generator.nextRoleId());
        assertEquals(new PermissionId(1), generator.nextPermissionId());
        assertEquals(new PermissionId(2), generator.nextPermissionId());
    }

    @Test
    void idGeneratorsOnSeparateDatabasesAreIndependent() {
        InMemoryIdGenerator first = new InMemoryIdGenerator(new InMemorySecurityDatabase());
        InMemoryIdGenerator second = new InMemoryIdGenerator(new InMemorySecurityDatabase());

        first.nextUserId();

        assertEquals(new UserId(1), second.nextUserId());
    }

    @Test
    void idGeneratorRejectsNullDatabase() {
        assertThrows(NullPointerException.class, () -> new InMemoryIdGenerator(null));
    }

    @Test
    void sessionIsEmptyInitially() {
        assertTrue(new InMemorySession().get().isEmpty());
    }

    @Test
    void sessionStoresAndClears() {
        InMemorySession session = new InMemorySession();
        LoginSession login = new LoginSession(new UserId(1), "alice", 1L);

        session.set(login);
        assertEquals(Optional.of(login), session.get());

        session.clear();
        assertTrue(session.get().isEmpty());
    }

    @Test
    void sessionIsNotSharedBetweenInstances() {
        InMemorySession first = new InMemorySession();
        InMemorySession second = new InMemorySession();

        first.set(new LoginSession(new UserId(1), "alice", 1L));

        assertTrue(second.get().isEmpty());
    }

    @Test
    void registryResolvesRegisteredObject() {
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        SecuritySystem system = new SecuritySystem(3);

        registry.register(system);

        assertEquals(Optional.of(system), registry.resolve(system.securedObjectId()));
    }

    @Test
    void registryDoesNotResolveUnknownObject() {
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();

        assertTrue(registry.resolve(new SecuritySystem(3).securedObjectId()).isEmpty());
    }

    @Test
    void registryRejectsDuplicateObjectIdWithoutReplacingOriginal() {
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        SecuritySystem original = new SecuritySystem(3);
        SecuritySystem duplicate = new SecuritySystem(3);
        registry.register(original);

        assertThrows(SecuredObjectAlreadyRegisteredException.class, () -> registry.register(duplicate));
        assertEquals(Optional.of(original), registry.resolve(original.securedObjectId()));
    }

    @Test
    void registryUnregistersObject() {
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        SecuritySystem system = new SecuritySystem(3);
        registry.register(system);

        registry.unregister(system.securedObjectId());

        assertTrue(registry.resolve(system.securedObjectId()).isEmpty());
    }

    @Test
    void registryRejectsNullArguments() {
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();

        assertThrows(NullPointerException.class, () -> registry.register(null));
        assertThrows(NullPointerException.class, () -> registry.resolve(null));
        assertThrows(NullPointerException.class, () -> registry.unregister(null));
    }

    @Test
    void registriesAreIndependent() {
        InMemorySecuredObjectRegistry first = new InMemorySecuredObjectRegistry();
        InMemorySecuredObjectRegistry second = new InMemorySecuredObjectRegistry();
        SecuritySystem system = new SecuritySystem(1);

        first.register(system);

        assertNotEquals(first.resolve(system.securedObjectId()), second.resolve(system.securedObjectId()));
    }
}
