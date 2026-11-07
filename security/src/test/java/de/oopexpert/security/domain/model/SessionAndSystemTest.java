package de.oopexpert.security.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.UserId;

import org.junit.jupiter.api.Test;

class SessionAndSystemTest {

    @Test
    void loginSessionExposesValues() {
        LoginSession session = new LoginSession(new UserId(1), "alice", 100L);

        assertEquals(new UserId(1), session.userId());
        assertEquals("alice", session.username());
        assertEquals(100L, session.loginTimestamp());
    }

    @Test
    void loginSessionRejectsNullUserId() {
        assertThrows(IllegalArgumentException.class, () -> new LoginSession(null, "alice", 1L));
    }

    @Test
    void loginSessionRejectsBlankUsername() {
        assertThrows(IllegalArgumentException.class, () -> new LoginSession(new UserId(1), " ", 1L));
        assertThrows(IllegalArgumentException.class, () -> new LoginSession(new UserId(1), null, 1L));
    }

    @Test
    void loginSessionRejectsNonPositiveTimestamp() {
        assertThrows(IllegalArgumentException.class, () -> new LoginSession(new UserId(1), "alice", 0L));
    }

    @Test
    void securitySystemUsesDefaultId() {
        assertEquals(SecuritySystem.SYSTEM_ID, new SecuritySystem().getId());
    }

    @Test
    void securitySystemRejectsNonPositiveId() {
        assertThrows(IllegalArgumentException.class, () -> new SecuritySystem(0));
    }

    @Test
    void securitySystemTypeIdIsClassName() {
        assertEquals(SecuritySystem.class.getName(), new SecuritySystem().getTypeId());
    }

    @Test
    void securitySystemProducesMatchingSecuredObjectId() {
        assertEquals(
                new SecuredObjectId(5, SecuritySystem.class.getName()),
                new SecuritySystem(5).securedObjectId());
    }

    @Test
    void securitySystemEqualsIsBasedOnId() {
        assertEquals(new SecuritySystem(2), new SecuritySystem(2));
        assertEquals(new SecuritySystem(2).hashCode(), new SecuritySystem(2).hashCode());
        assertNotEquals(new SecuritySystem(2), new SecuritySystem(3));
    }
}
