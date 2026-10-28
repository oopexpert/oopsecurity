package de.oopexpert.security.domain.model;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.permission;
import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.domain.model.ids.PermissionId;

import org.junit.jupiter.api.Test;

class PermissionTest {

    @Test
    void exposesConstructorArguments() {
        User alice = user(1, "alice");
        Right read = right(1, "READ");

        Permission permission = permission(9, alice, read, target(1));

        assertEquals(new PermissionId(9), permission.getId());
        assertEquals(alice, permission.getSubject());
        assertEquals(read, permission.getAuthority());
        assertEquals(target(1), permission.getTarget());
    }

    @Test
    void rejectsNullArguments() {
        User alice = user(1, "alice");
        Right read = right(1, "READ");
        PermissionId id = new PermissionId(1);

        assertThrows(NullPointerException.class, () -> new Permission(null, alice, read, target(1)));
        assertThrows(NullPointerException.class, () -> new Permission(id, null, read, target(1)));
        assertThrows(NullPointerException.class, () -> new Permission(id, alice, null, target(1)));
        assertThrows(NullPointerException.class, () -> new Permission(id, alice, read, null));
    }

    @Test
    void equalsIgnoresId() {
        Permission first = permission(1, user(1, "alice"), right(1, "READ"), target(1));
        Permission second = permission(2, user(1, "alice"), right(1, "READ"), target(1));

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void differsInSubject() {
        assertNotEquals(
                permission(1, user(1, "alice"), right(1, "READ"), target(1)),
                permission(1, group(1, "team"), right(1, "READ"), target(1)));
    }

    @Test
    void differsInAuthority() {
        assertNotEquals(
                permission(1, user(1, "alice"), right(1, "READ"), target(1)),
                permission(1, user(1, "alice"), right(2, "WRITE"), target(1)));
    }

    @Test
    void differsInTarget() {
        assertNotEquals(
                permission(1, user(1, "alice"), right(1, "READ"), target(1)),
                permission(1, user(1, "alice"), right(1, "READ"), target(2)));
    }
}
