package de.oopexpert.security.domain.service;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.User;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class SubjectHierarchyResolverTest {

    private final SubjectHierarchyResolver resolver = new SubjectHierarchyResolver();

    @Test
    void effectiveSubjectsContainsOnlySubjectWithoutGroups() {
        User alice = user(1, "alice");

        Set<AbstractUser> result = resolver.effectiveSubjects(alice, List.of());

        assertEquals(Set.of(alice), result);
    }

    @Test
    void effectiveSubjectsIncludesDirectGroup() {
        User alice = user(1, "alice");
        Group team = group(1, "team");
        team.addMember(alice);

        assertEquals(Set.of(alice, team), resolver.effectiveSubjects(alice, List.of(team)));
    }

    @Test
    void effectiveSubjectsIncludesNestedGroups() {
        User alice = user(1, "alice");
        Group team = group(1, "team");
        Group organisation = group(2, "organisation");
        team.addMember(alice);
        organisation.addMember(team);

        assertEquals(
                Set.of(alice, team, organisation),
                resolver.effectiveSubjects(alice, List.of(team, organisation)));
    }

    @Test
    void effectiveSubjectsIgnoresGroupsWithoutMembership() {
        User alice = user(1, "alice");
        Group other = group(1, "other");
        other.addMember(user(2, "bob"));

        assertEquals(Set.of(alice), resolver.effectiveSubjects(alice, List.of(other)));
    }

    @Test
    void effectiveSubjectsStartingFromGroupIncludesParents() {
        Group team = group(1, "team");
        Group organisation = group(2, "organisation");
        organisation.addMember(team);

        assertEquals(Set.of(team, organisation), resolver.effectiveSubjects(team, List.of(organisation)));
    }

    @Test
    void effectiveSubjectsResultIsUnmodifiable() {
        Set<AbstractUser> result = resolver.effectiveSubjects(user(1, "alice"), List.of());

        assertThrows(UnsupportedOperationException.class, () -> result.add(user(2, "bob")));
    }

    @Test
    void effectiveSubjectsRejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> resolver.effectiveSubjects(null, List.of()));
        assertThrows(NullPointerException.class, () -> resolver.effectiveSubjects(user(1, "a"), null));
    }

    @Test
    void wouldCreateCycleForSameGroup() {
        Group team = group(1, "team");

        assertTrue(resolver.wouldCreateCycle(team, team));
    }

    @Test
    void wouldCreateCycleWhenMemberContainsParent() {
        Group parent = group(1, "parent");
        Group child = group(2, "child");
        child.addMember(parent);

        assertTrue(resolver.wouldCreateCycle(parent, child));
    }

    @Test
    void wouldNotCreateCycleForUnrelatedGroup() {
        assertFalse(resolver.wouldCreateCycle(group(1, "a"), group(2, "b")));
    }

    @Test
    void wouldNotCreateCycleForUser() {
        assertFalse(resolver.wouldCreateCycle(group(1, "a"), user(1, "alice")));
    }

    @Test
    void wouldCreateCycleRejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> resolver.wouldCreateCycle(null, user(1, "a")));
        assertThrows(NullPointerException.class, () -> resolver.wouldCreateCycle(group(1, "a"), null));
    }
}
