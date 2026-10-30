package de.oopexpert.security.domain.service;

import static de.oopexpert.security.testsupport.TestFixtures.right;
import static de.oopexpert.security.testsupport.TestFixtures.role;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;

import java.util.Set;

import org.junit.jupiter.api.Test;

class RightHierarchyResolverTest {

    private final RightHierarchyResolver resolver = new RightHierarchyResolver();

    @Test
    void rightResolvesToItself() {
        Right read = right(1, "READ");

        assertEquals(Set.of(read), resolver.effectiveRights(read));
    }

    @Test
    void deletedRightDoesNotResolve() {
        Right read = right(1, "READ");
        read.markDeleted();

        assertEquals(Set.of(), resolver.effectiveRights(read));
    }

    @Test
    void deletedContainedRightDoesNotResolveThroughRole() {
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");
        read.markDeleted();
        reader.addRight(read);

        assertEquals(Set.of(reader), resolver.effectiveRights(reader));
    }

    @Test
    void deletedNestedRoleAndItsContentsDoNotResolveThroughParentRole() {
        Role parent = role(1, "Parent");
        Role nested = role(2, "Nested");
        Right read = right(1, "READ");
        nested.addRight(read);
        nested.markDeleted();
        parent.addRight(nested);

        assertEquals(Set.of(parent), resolver.effectiveRights(parent));
    }

    @Test
    void emptyRoleResolvesToItself() {
        Role reader = role(1, "Reader");

        assertEquals(Set.of(reader), resolver.effectiveRights(reader));
    }

    @Test
    void roleResolvesToItselfAndContainedRights() {
        Role reader = role(1, "Reader");
        Right read = right(1, "READ");
        reader.addRight(read);

        assertEquals(Set.of(reader, read), resolver.effectiveRights(reader));
    }

    @Test
    void nestedRolesAreResolvedTransitively() {
        Role superWriter = role(1, "SuperWriter");
        Role writer = role(2, "Writer");
        Right write = right(1, "WRITE");
        superWriter.addRight(writer);
        writer.addRight(write);

        assertEquals(Set.of(superWriter, writer, write), resolver.effectiveRights(superWriter));
    }

    @Test
    void sharedRightIsReportedOnce() {
        Role top = role(1, "top");
        Role left = role(2, "left");
        Role rightRole = role(3, "right");
        Right shared = right(1, "SHARED");
        top.addRight(left);
        top.addRight(rightRole);
        left.addRight(shared);
        rightRole.addRight(shared);

        Set<AbstractRight> result = resolver.effectiveRights(top);

        assertEquals(4, result.size());
    }

    @Test
    void resultIsUnmodifiable() {
        Set<AbstractRight> result = resolver.effectiveRights(right(1, "READ"));

        assertThrows(UnsupportedOperationException.class, () -> result.add(right(2, "WRITE")));
    }

    @Test
    void rejectsNull() {
        assertThrows(NullPointerException.class, () -> resolver.effectiveRights(null));
    }
}
