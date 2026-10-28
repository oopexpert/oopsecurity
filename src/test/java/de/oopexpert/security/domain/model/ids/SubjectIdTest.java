package de.oopexpert.security.domain.model.ids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SubjectIdTest {

    @Test
    void ofUserIdCreatesUserSubject() {
        SubjectId id = SubjectId.of(new UserId(3));

        assertTrue(id.isUser());
        assertFalse(id.isGroup());
        assertEquals(new UserId(3), id.asUserId());
    }

    @Test
    void ofGroupIdCreatesGroupSubject() {
        SubjectId id = SubjectId.of(new GroupId(4));

        assertTrue(id.isGroup());
        assertFalse(id.isUser());
        assertEquals(new GroupId(4), id.asGroupId());
    }

    @Test
    void asGroupIdFailsForUser() {
        assertThrows(IllegalStateException.class, () -> SubjectId.of(new UserId(1)).asGroupId());
    }

    @Test
    void asUserIdFailsForGroup() {
        assertThrows(IllegalStateException.class, () -> SubjectId.of(new GroupId(1)).asUserId());
    }

    @Test
    void rejectsNullTypeAndNonPositiveValue() {
        assertThrows(IllegalArgumentException.class, () -> new SubjectId(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new SubjectId(SubjectType.USER, 0));
    }
}
