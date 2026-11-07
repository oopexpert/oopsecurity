package de.oopexpert.security.domain.model;

import static de.oopexpert.security.testsupport.TestFixtures.group;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.SubjectType;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;

import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void rejectsNonPositiveId() {
        assertThrows(DomainInvariantException.class, () -> new User(0, "alice", "hash"));
    }

    @Test
    void rejectsBlankName() {
        assertThrows(DomainInvariantException.class, () -> new User(1, "  ", "hash"));
    }

    @Test
    void rejectsNameLongerThan30Characters() {
        assertThrows(DomainInvariantException.class, () -> new User(1, "a".repeat(31), "hash"));
    }

    @Test
    void acceptsNameWithExactly30Characters() {
        assertEquals(30, new User(1, "a".repeat(30), "hash").getName().length());
    }

    @Test
    void trimsName() {
        assertEquals("alice", new User(1, "  alice  ", "hash").getName());
    }

    @Test
    void renameReplacesName() {
        User user = user(1, "alice");

        user.rename("bob");

        assertEquals("bob", user.getName());
    }

    @Test
    void rejectsBlankPasswordHash() {
        assertThrows(IllegalArgumentException.class, () -> new User(1, "alice", " "));
        assertThrows(IllegalArgumentException.class, () -> new User(1, "alice", null));
    }

    @Test
    void setPasswordHashReplacesHash() {
        User user = user(1, "alice");

        user.setPasswordHash("new-hash");

        assertEquals("new-hash", user.getPasswordHash());
    }

    @Test
    void subjectIdIsOfTypeUser() {
        assertEquals(new SubjectId(SubjectType.USER, 7), user(7, "alice").getSubjectId());
    }

    @Test
    void equalsIsBasedOnIdAndType() {
        assertEquals(user(1, "alice"), user(1, "other"));
        assertEquals(user(1, "alice").hashCode(), user(1, "other").hashCode());
        assertNotEquals(user(1, "alice"), user(2, "alice"));
    }

    @Test
    void userAndGroupWithSameIdAreNotEqual() {
        assertFalse(user(1, "x").equals(group(1, "x")));
        assertTrue(user(1, "x").equals(user(1, "x")));
    }

    @Test
    void toStringDoesNotContainPasswordHash() {
        assertFalse(user(1, "alice").toString().contains("hash-1"));
    }

    @Test
    void newUserDoesNotRequirePasswordChange() {
        assertFalse(user(1, "alice").isPasswordChangeRequired());
    }

    @Test
    void requirePasswordChangeSetsFlagUntilPasswordIsChanged() {
        User alice = user(1, "alice");
        alice.requirePasswordChange();
        assertTrue(alice.isPasswordChangeRequired());

        alice.changePassword("new-hash");

        assertFalse(alice.isPasswordChangeRequired());
        assertEquals("new-hash", alice.getPasswordHash());
    }

    @Test
    void changePasswordRejectsBlankHashAndKeepsFlag() {
        User alice = user(1, "alice");
        alice.requirePasswordChange();

        assertThrows(IllegalArgumentException.class, () -> alice.changePassword(" "));

        assertTrue(alice.isPasswordChangeRequired());
    }

    @Test
    void setPasswordHashKeepsPendingPasswordChange() {
        User alice = user(1, "alice");
        alice.requirePasswordChange();

        alice.setPasswordHash("other-hash");

        assertTrue(alice.isPasswordChangeRequired());
    }
}
