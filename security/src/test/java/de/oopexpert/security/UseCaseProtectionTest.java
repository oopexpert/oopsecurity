package de.oopexpert.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.exception.NotAuthenticatedException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.AuthorityType;
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.SubjectType;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.testsupport.FastPasswordHasher;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Meta test: Keine Methode des Use Cases darf ohne Anmeldung nutzbar sein, ausser den ausdruecklich
 * offenen Methoden. Neue Methoden sind dadurch standardmaessig geschuetzt.
 */
class UseCaseProtectionTest {

    private static final Set<String> OPEN_METHODS = Set.of("login", "logout", "currentLogin");

    @Test
    void everyNonOpenUseCaseMethodRejectsAnonymousCallers() throws ReflectiveOperationException {
        SecurityUseCase useCase = SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())).useCase();
        List<String> unprotected = new ArrayList<>();
        int checked = 0;

        for (Method method : SecurityUseCase.class.getMethods()) {
            if (OPEN_METHODS.contains(method.getName())) {
                continue;
            }
            checked++;
            Object[] arguments = dummyArguments(method);
            try {
                method.invoke(useCase, arguments);
                unprotected.add(method.getName() + " (no exception)");
            } catch (InvocationTargetException e) {
                if (!(e.getCause() instanceof NotAuthenticatedException)) {
                    unprotected.add(method.getName() + " (" + e.getCause() + ")");
                }
            }
        }

        assertTrue(checked > 20, "reflection found too few methods: " + checked);
        assertEquals(List.of(), unprotected);
    }

    @Test
    void openMethodsExist() {
        List<String> names = new ArrayList<>();
        for (Method method : SecurityUseCase.class.getMethods()) {
            names.add(method.getName());
        }

        assertTrue(names.containsAll(OPEN_METHODS));
    }

    private static Object[] dummyArguments(Method method) throws ReflectiveOperationException {
        Class<?>[] types = method.getParameterTypes();
        Object[] arguments = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            arguments[i] = dummy(types[i]);
        }
        return arguments;
    }

    private static Object dummy(Class<?> type) throws ReflectiveOperationException {
        if (type == UserId.class) {
            return new UserId(1);
        }
        if (type == GroupId.class) {
            return new GroupId(1);
        }
        if (type == RightId.class) {
            return new RightId(1);
        }
        if (type == RoleId.class) {
            return new RoleId(1);
        }
        if (type == PermissionId.class) {
            return new PermissionId(1);
        }
        if (type == SubjectId.class) {
            return new SubjectId(SubjectType.USER, 1);
        }
        if (type == AuthorityId.class) {
            return new AuthorityId(AuthorityType.RIGHT, 1);
        }
        if (type == SecuredObjectId.class) {
            return new SecuredObjectId(1, "test.Type");
        }
        if (type == de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand.class) {
            return new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(null, null);
        }
        if (type == de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand.class) {
            return new de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand(null, null, null);
        }
        if (type == de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand.class) {
            return new de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand(null, null);
        }
        if (type == String.class) {
            return SecuritySystem.class.getName();
        }
        if (type == Class.class) {
            return SecuritySystem.class;
        }
        if (type == SecuredObject.class) {
            return new SecuritySystem(2);
        }
        if (type == DeleteGroupCommand.class) {
            return new DeleteGroupCommand(null);
        }
        if (type == de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand.class) {
            return new de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand(null);
        }
        if (type == RenameGroupCommand.class) {
            return new RenameGroupCommand(null, null);
        }
        if (type == DeleteRightCommand.class) {
            return new DeleteRightCommand(null);
        }
        if (type == RenameRightCommand.class) {
            return new RenameRightCommand(null, null);
        }
        if (type == DeleteRoleCommand.class) {
            return new DeleteRoleCommand(null);
        }
        if (type == RenameRoleCommand.class) {
            return new RenameRoleCommand(null, null);
        }
        if (type.isRecord()) {
            RecordComponent[] components = type.getRecordComponents();
            Class<?>[] componentTypes = new Class<?>[components.length];
            Object[] values = new Object[components.length];
            for (int i = 0; i < components.length; i++) {
                componentTypes[i] = components[i].getType();
                values[i] = null;
            }
            Object created = type.getDeclaredConstructor(componentTypes).newInstance(values);
            assertInstanceOf(type, created);
            return created;
        }
        throw new IllegalArgumentException("No dummy value for " + type);
    }
}
