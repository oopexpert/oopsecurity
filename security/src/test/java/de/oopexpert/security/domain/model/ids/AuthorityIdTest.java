package de.oopexpert.security.domain.model.ids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AuthorityIdTest {

    @Test
    void ofRightIdCreatesRightAuthority() {
        AuthorityId id = AuthorityId.of(new RightId(3));

        assertTrue(id.isRight());
        assertFalse(id.isRole());
        assertEquals(new RightId(3), id.asRightId());
    }

    @Test
    void ofRoleIdCreatesRoleAuthority() {
        AuthorityId id = AuthorityId.of(new RoleId(4));

        assertTrue(id.isRole());
        assertFalse(id.isRight());
        assertEquals(new RoleId(4), id.asRoleId());
    }

    @Test
    void asRoleIdFailsForRight() {
        assertThrows(IllegalStateException.class, () -> AuthorityId.of(new RightId(1)).asRoleId());
    }

    @Test
    void asRightIdFailsForRole() {
        assertThrows(IllegalStateException.class, () -> AuthorityId.of(new RoleId(1)).asRightId());
    }

    @Test
    void rejectsNullTypeAndNonPositiveValue() {
        assertThrows(IllegalArgumentException.class, () -> new AuthorityId(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new AuthorityId(AuthorityType.RIGHT, 0));
    }
}
