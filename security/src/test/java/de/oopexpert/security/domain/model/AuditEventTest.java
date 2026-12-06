package de.oopexpert.security.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AuditEventTest {

    @Test
    void fiveArgumentConstructorAndNullDetailsUseEmptyDetails() {
        AuditEvent legacy = new AuditEvent(1L, "alice", "LOGIN", null, AuditEvent.Outcome.SUCCESS);
        AuditEvent nullDetails = new AuditEvent(1L, "alice", "LOGIN", null, AuditEvent.Outcome.SUCCESS, null);

        assertEquals("", legacy.details());
        assertEquals(legacy, nullDetails);
    }
}
