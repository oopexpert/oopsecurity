package de.oopexpert.security.adapters.outbound.inmemory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

class SecuredObjectResolverRouterTest {

    @Test
    void registersAndResolvesConsumerOwnedBusinessObjectWithoutOwningItsLifecycle() {
        InMemorySecuredObjectRegistry internalRegistry = new InMemorySecuredObjectRegistry();
        Map<SecuredObjectId, SecuredObject> consumerObjects = new ConcurrentHashMap<>();
        BusinessObjectResolverPort consumerResolver = id -> Optional.ofNullable(consumerObjects.get(id));
        SecuredObjectResolverRouter router = new SecuredObjectResolverRouter(internalRegistry, consumerResolver);
        TestBusinessObject businessObject = new TestBusinessObject(42);
        consumerObjects.put(SecuredObjectId.of(businessObject), businessObject);

        router.register(businessObject);
        assertSame(businessObject, router.resolve(SecuredObjectId.of(businessObject)).orElseThrow());

        router.unregister(SecuredObjectId.of(businessObject));

        assertTrue(router.resolve(SecuredObjectId.of(businessObject)).isEmpty());
        assertSame(businessObject, consumerResolver.resolve(SecuredObjectId.of(businessObject)).orElseThrow());
        assertEquals(0, internalRegistry.snapshot().size());
    }

    @Test
    void registerRejectsMissingConsumerObject() {
        InMemorySecuredObjectRegistry registry = new InMemorySecuredObjectRegistry();
        SecuredObjectResolverRouter router = new SecuredObjectResolverRouter(registry, id -> Optional.empty());

        NotFoundException failure = assertThrows(NotFoundException.class,
                () -> router.register(new TestBusinessObject(43)));

        assertTrue(failure.getMessage().startsWith("BusinessObject mit der ID '"));
        assertTrue(failure.getMessage().endsWith("' wurde nicht gefunden."));
        assertTrue(registry.snapshot().isEmpty());
    }

    @Test
    void routesSecurityOwnedObjectsToInternalRegistry() {
        InMemorySecuredObjectRegistry internalRegistry = new InMemorySecuredObjectRegistry();
        SecuredObjectResolverRouter router = new SecuredObjectResolverRouter(internalRegistry, id -> Optional.empty());
        SecuritySystem system = new SecuritySystem();
        Group group = new Group(1, "team");

        router.register(system);
        router.register(group);

        assertSame(system, router.resolve(system.securedObjectId()).orElseThrow());
        assertSame(group, router.resolve(group.securedObjectId()).orElseThrow());
    }

    private record TestBusinessObject(long id) implements SecuredObject {

        @Override
        public long getId() {
            return id;
        }

        @Override
        public String getTypeId() {
            return TestBusinessObject.class.getName();
        }
    }
}
