package de.oopexpert.security.domain.model;

import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.AuthorityType;

import org.junit.jupiter.api.Test;

class RoleTest {

    @Test
    void newRoleContainsNoRights() {
        assertTrue(role(1, "Reader").getContainedRights().isEmpty());
    }

    @Test
    void addRightAddsRight() {
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");

        reader.addRight(read);

        assertTrue(reader.getContainedRights().contains(read));
    }

    @Test
    void addRightRejectsNull() {
        assertThrows(NullPointerException.class, () -> role(1, "Reader").addRight(null));
    }

    @Test
    void roleCannotContainItself() {
        Role reader = role(1, "Reader");

        assertThrows(DomainInvariantException.class, () -> reader.addRight(reader));
    }

    @Test
    void rejectsDirectCycle() {
        Role parent = role(1, "parent");
        Role child = role(2, "child");
        parent.addRight(child);

        assertThrows(DomainInvariantException.class, () -> child.addRight(parent));
    }

    @Test
    void rejectsTransitiveCycle() {
        Role a = role(1, "a");
        Role b = role(2, "b");
        Role c = role(3, "c");
        a.addRight(b);
        b.addRight(c);

        assertThrows(DomainInvariantException.class, () -> c.addRight(a));
    }

    @Test
    void removeRightRemovesRight() {
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");
        reader.addRight(read);

        reader.removeRight(read);

        assertTrue(reader.getContainedRights().isEmpty());
    }

    @Test
    void containedRightsViewIsUnmodifiable() {
        Role reader = role(1, "Reader");

        assertThrows(UnsupportedOperationException.class,
                () -> reader.getContainedRights().add(right(1, "READ")));
    }

    @Test
    void containsTransitivelyFindsNestedRight() {
        Role outer = role(1, "outer");
        Role inner = role(2, "inner");
        Right read = right(1, "READ");
        outer.addRight(inner);
        inner.addRight(read);

        assertTrue(outer.containsTransitively(read));
        assertFalse(outer.containsTransitively(right(2, "WRITE")));
    }

    @Test
    void authorityIdIsOfTypeRole() {
        assertEquals(new AuthorityId(AuthorityType.ROLE, 4), role(4, "Reader").getAuthorityId());
    }

    @Test
    void rightAndRoleWithSameIdAreNotEqual() {
        assertNotEquals(right(1, "X"), role(1, "X"));
    }

    @Test
    void rightAuthorityIdIsOfTypeRight() {
        assertEquals(new AuthorityId(AuthorityType.RIGHT, 3), right(3, "READ").getAuthorityId());
    }

    @Test
    void rightNameIsLimitedTo100Characters() {
        assertEquals(100, right(1, "a".repeat(100)).getName().length());
        assertThrows(IllegalArgumentException.class, () -> right(1, "a".repeat(101)));
    }

    @Test
    void rejectsNonPositiveId() {
        assertThrows(IllegalArgumentException.class, () -> right(0, "READ"));
        assertThrows(IllegalArgumentException.class, () -> role(-1, "Reader"));
    }

    @Test
    void rejectsBlankName() {
        assertThrows(IllegalArgumentException.class, () -> right(1, " "));
        assertThrows(IllegalArgumentException.class, () -> role(1, null));
    }
}
