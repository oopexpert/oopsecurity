package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class SecurityApplicationServiceSecuredObjectTest {

    @Test
    void registerSecuredObjectRegistersNewObject() {
        ServiceHarness h = new ServiceHarness();
        SecuredObject object = new TestSecuredObject(21);
        when(h.securedObjectResolver.resolve(de.oopexpert.security.domain.model.ids.SecuredObjectId.of(object)))
                .thenReturn(Optional.empty());

        h.service.registerSecuredObject(new RegisterSecuredObjectCommand(object));

        verify(h.guard).require(SecurityAction.SECURED_OBJECT_REGISTER, h.rootTarget);
        verify(h.securedObjectResolver).register(object);
    }

    @Test
    void registerSecuredObjectRejectsExistingId() {
        ServiceHarness h = new ServiceHarness();
        SecuredObject object = new TestSecuredObject(22);
        when(h.securedObjectResolver.resolve(de.oopexpert.security.domain.model.ids.SecuredObjectId.of(object)))
                .thenReturn(Optional.of(object));

        assertThrows(SecuredObjectAlreadyRegisteredException.class,
                () -> h.service.registerSecuredObject(new RegisterSecuredObjectCommand(object)));

        verify(h.securedObjectResolver, never()).register(any());
    }

    @Test
    void unregisterSecuredObjectDeletesItsPermissionsAndUnregistersIt() {
        ServiceHarness h = new ServiceHarness();
        SecuredObject object = new TestSecuredObject(23);
        var objectId = de.oopexpert.security.domain.model.ids.SecuredObjectId.of(object);
        Permission first = permission(1, user(1, "alice"), right(1, "READ"), objectId);
        Permission second = permission(2, user(2, "bob"), right(2, "WRITE"), objectId);
        Permission unrelated = permission(3, user(3, "carol"), right(3, "LIST"), target(30));
        when(h.securedObjectResolver.resolve(objectId)).thenReturn(Optional.of(object));
        when(h.permissionRepository.findAll()).thenReturn(List.of(first, unrelated, second));

        h.service.unregisterSecuredObject(new UnregisterSecuredObjectCommand(objectId));

        verify(h.guard).require(SecurityAction.SECURED_OBJECT_UNREGISTER, h.rootTarget);
        verify(h.permissionRepository).delete(first);
        verify(h.permissionRepository).delete(second);
        verify(h.permissionRepository, never()).delete(unrelated);
        verify(h.securedObjectResolver).unregister(objectId);
    }

    @Test
    void unregisterSecuredObjectRejectsUnknownObject() {
        ServiceHarness h = new ServiceHarness();
        var objectId = target(31);
        when(h.securedObjectResolver.resolve(objectId)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> h.service.unregisterSecuredObject(new UnregisterSecuredObjectCommand(objectId)));

        verifyNoInteractions(h.permissionRepository, h.administrationPolicy);
        verify(h.securedObjectResolver, never()).unregister(any());
    }

    @Test
    void unregisterSecuredObjectProtectsSecuritySystemRoot() {
        ServiceHarness h = new ServiceHarness();
        SecuritySystem system = new SecuritySystem(32);
        when(h.securedObjectResolver.resolve(h.rootTarget)).thenReturn(Optional.of(system));

        assertThrows(SystemObjectProtectedException.class,
                () -> h.service.unregisterSecuredObject(new UnregisterSecuredObjectCommand(h.rootTarget)));

        verifyNoInteractions(h.permissionRepository, h.administrationPolicy);
        verify(h.securedObjectResolver, never()).unregister(any());
    }

    @Test
    void unregisterSecuredObjectChecksAdministratorBeforeChangingState() {
        ServiceHarness h = new ServiceHarness();
        SecuredObject object = new TestSecuredObject(33);
        var objectId = de.oopexpert.security.domain.model.ids.SecuredObjectId.of(object);
        Permission permission = permission(4, user(1, "alice"), right(4, "READ"), objectId);
        when(h.securedObjectResolver.resolve(objectId)).thenReturn(Optional.of(object));
        when(h.permissionRepository.findAll()).thenReturn(List.of(permission));
        doThrow(new LastAdminRightRevokeException()).when(h.administrationPolicy)
                .assertAdministratorRemains(eq(h.rootTarget), any(), any(), eq(List.of()));

        assertThrows(LastAdminRightRevokeException.class,
                () -> h.service.unregisterSecuredObject(new UnregisterSecuredObjectCommand(objectId)));

        verify(h.permissionRepository, never()).delete(any());
        verify(h.securedObjectResolver, never()).unregister(any());
    }

    @Test
    void registerAndUnregisterRequireTheirSpecificActions() {
        ServiceHarness h = new ServiceHarness();
        SecuredObject object = new TestSecuredObject(34);
        var objectId = de.oopexpert.security.domain.model.ids.SecuredObjectId.of(object);
        doThrow(new AccessDeniedException("register"))
                .when(h.guard).require(SecurityAction.SECURED_OBJECT_REGISTER, h.rootTarget);
        doThrow(new AccessDeniedException("unregister"))
                .when(h.guard).require(SecurityAction.SECURED_OBJECT_UNREGISTER, h.rootTarget);

        assertThrows(AccessDeniedException.class,
                () -> h.service.registerSecuredObject(new RegisterSecuredObjectCommand(object)));
        assertThrows(AccessDeniedException.class,
                () -> h.service.unregisterSecuredObject(new UnregisterSecuredObjectCommand(objectId)));

        verifyNoInteractions(h.securedObjectResolver);
    }

    private record TestSecuredObject(long id) implements SecuredObject {

        @Override
        public long getId() {
            return id;
        }

        @Override
        public String getTypeId() {
            return TestSecuredObject.class.getName();
        }
    }
}
