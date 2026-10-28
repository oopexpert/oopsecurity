package de.oopexpert.security.adapters.outbound.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import de.oopexpert.security.domain.model.AuditEvent;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SystemAdaptersTest {

    @Test
    void systemClockReturnsCurrentTime() {
        long before = System.currentTimeMillis();
        long now = new SystemClock().currentTimeMillis();
        long after = System.currentTimeMillis();

        assertTrue(now >= before && now <= after);
    }

    @Test
    void auditLogsAllowedEventsAsInfo() {
        System.Logger logger = mock(System.Logger.class);

        new SystemLoggerAudit(logger).record(new AuditEvent(
                1L, "alice", "USER_CREATE", "root#1", AuditEvent.Outcome.ALLOWED));

        verify(logger).log(eq(System.Logger.Level.INFO), anyString(), any(Object[].class));
    }

    @Test
    void auditLogsDeniedEventsAsWarning() {
        System.Logger logger = mock(System.Logger.class);

        new SystemLoggerAudit(logger).record(new AuditEvent(
                1L, null, "LOGIN", null, AuditEvent.Outcome.FAILURE));

        verify(logger).log(eq(System.Logger.Level.WARNING), anyString(), any(Object[].class));
    }

    @Test
    void auditNeutralizesControlCharactersInPrincipal() {
        System.Logger logger = mock(System.Logger.class);

        new SystemLoggerAudit(logger).record(new AuditEvent(
                1L, "evil\nuser", "LOGIN", null, AuditEvent.Outcome.FAILURE));

        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(logger).log(eq(System.Logger.Level.WARNING), anyString(), parameters.capture());
        assertEquals("evil_user", parameters.getValue()[1]);
        for (Object parameter : parameters.getValue()) {
            assertFalse(String.valueOf(parameter).contains("\n"));
        }
    }

    @Test
    void auditRejectsNullEvent() {
        assertThrows(NullPointerException.class, () -> new SystemLoggerAudit(mock(System.Logger.class)).record(null));
    }

    @Test
    void auditEventRequiresActionAndOutcome() {
        assertThrows(IllegalArgumentException.class,
                () -> new AuditEvent(1L, "alice", " ", null, AuditEvent.Outcome.ALLOWED));
        assertThrows(IllegalArgumentException.class, () -> new AuditEvent(1L, "alice", "A", null, null));
    }
}