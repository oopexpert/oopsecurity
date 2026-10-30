package de.oopexpert.security.domain.model;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.SubjectType;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import org.junit.jupiter.api.Test;

class GroupTest {

    @Test
    void newGroupHasNoMembers() {
        assertTrue(group(1, "team").getMembers().isEmpty());
    }

    @Test
    void addMemberAddsUser() {
        Group team = group(1, "team");
        User alice = user(1, "alice");

        team.addMember(alice);

        assertTrue(team.getMembers().contains(alice));
    }

    @Test
    void addMemberIsIdempotent() {
        Group team = group(1, "team");

        team.addMember(user(1, "alice"));
        team.addMember(user(1, "alice"));

        assertEquals(1, team.getMembers().size());
    }

    @Test
    void addMemberRejectsNull() {
        assertThrows(NullPointerException.class, () -> group(1, "team").addMember(null));
    }

    @Test
    void groupCannotContainItself() {
        Group team = group(1, "team");

        assertThrows(DomainInvariantException.class, () -> team.addMember(team));
    }

    @Test
    void rejectsDirectCycle() {
        Group parent = group(1, "parent");
        Group child = group(2, "child");
        parent.addMember(child);

        assertThrows(DomainInvariantException.class, () -> child.addMember(parent));
    }

    @Test
    void rejectsTransitiveCycle() {
        Group a = group(1, "a");
        Group b = group(2, "b");
        Group c = group(3, "c");
        a.addMember(b);
        b.addMember(c);

        assertThrows(DomainInvariantException.class, () -> c.addMember(a));
    }

    @Test
    void removeMemberRemovesMember() {
        Group team = group(1, "team");
        User alice = user(1, "alice");
        team.addMember(alice);

        team.removeMember(alice);

        assertTrue(team.getMembers().isEmpty());
    }

    @Test
    void removeMemberIgnoresUnknownMember() {
        Group team = group(1, "team");

        team.removeMember(user(1, "alice"));

        assertTrue(team.getMembers().isEmpty());
    }

    @Test
    void membersViewIsUnmodifiable() {
        Group team = group(1, "team");

        assertThrows(UnsupportedOperationException.class, () -> team.getMembers().add(user(1, "alice")));
    }

    @Test
    void containsTransitivelyFindsNestedMember() {
        Group outer = group(1, "outer");
        Group inner = group(2, "inner");
        User alice = user(1, "alice");
        outer.addMember(inner);
        inner.addMember(alice);

        assertTrue(outer.containsTransitively(alice));
        assertTrue(outer.containsTransitively(inner));
    }

    @Test
    void containsTransitivelyIsFalseForUnrelatedSubject() {
        Group outer = group(1, "outer");
        outer.addMember(user(1, "alice"));

        assertFalse(outer.containsTransitively(user(2, "bob")));
    }

    @Test
    void subjectIdIsOfTypeGroup() {
        assertEquals(new SubjectId(SubjectType.GROUP, 5), group(5, "team").getSubjectId());
    }

    @Test
    void groupIsAStableSecuredObjectTarget() {
        Group group = group(5, "team");

        assertEquals(Group.class.getName(), group.getTypeId());
        assertEquals(new SecuredObjectId(5, Group.class.getName()), group.securedObjectId());
    }
}
