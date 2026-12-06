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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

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

        new SystemLoggerAudit(logger).publish(new AuditEvent(
                1L, "alice", "USER_CREATE", "root#1", AuditEvent.Outcome.ALLOWED));

        verify(logger).log(eq(System.Logger.Level.INFO), anyString(), any(Object[].class));
    }

    @Test
    void auditLogsDeniedEventsAsWarning() {
        System.Logger logger = mock(System.Logger.class);

        new SystemLoggerAudit(logger).publish(new AuditEvent(
                1L, null, "LOGIN", null, AuditEvent.Outcome.FAILURE));

        verify(logger).log(eq(System.Logger.Level.WARNING), anyString(), any(Object[].class));
    }

    @Test
    void auditCanBeWrittenAsJsonLine() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        SystemLoggerAudit.json(output).publish(new AuditEvent(
                7L, "alice\"admin", "USER_CREATE", "root#1", AuditEvent.Outcome.ALLOWED));

        String json = bytes.toString(StandardCharsets.UTF_8).trim();
        assertTrue(json.startsWith("{\"type\":\"audit\""));
        assertTrue(json.contains("\"principal\":\"alice\\\"admin\""));
        assertTrue(json.contains("\"action\":\"USER_CREATE\""));
        assertTrue(json.contains("\"outcome\":\"ALLOWED\""));
        assertTrue(json.endsWith("}"));
    }

    @Test
    void auditDetailsAreIncludedOnlyWhenNonEmpty() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        SystemLoggerAudit logger = SystemLoggerAudit.json(output);

        logger.publish(new AuditEvent(7L, "alice", "PERMISSION_GRANT", "Client#1",
                AuditEvent.Outcome.SUCCESS, "subject=USER#2 bob"));
        logger.publish(new AuditEvent(8L, "alice", "LOGIN", "root#1", AuditEvent.Outcome.ALLOWED));

        String[] lines = bytes.toString(StandardCharsets.UTF_8).split("\\R");
        assertTrue(lines[0].contains("\"details\":\"subject=USER#2 bob\""));
        assertFalse(lines[1].contains("\"details\""));
    }

    @Test
    void systemLoggerIncludesDetailsOnlyWhenNonEmpty() {
        System.Logger logger = mock(System.Logger.class);

        new SystemLoggerAudit(logger).publish(new AuditEvent(7L, "alice", "PERMISSION_GRANT", "Client#1",
                AuditEvent.Outcome.SUCCESS, "subject=USER#2 bob"));
        new SystemLoggerAudit(logger).publish(new AuditEvent(8L, "alice", "LOGIN", "root#1",
                AuditEvent.Outcome.ALLOWED));

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(logger, org.mockito.Mockito.times(2)).log(eq(System.Logger.Level.INFO), message.capture(), any(Object[].class));
        assertTrue(message.getAllValues().get(0).contains("details={5}"));
        assertFalse(message.getAllValues().get(1).contains("details"));
        ArgumentCaptor<Object[]> parameters = ArgumentCaptor.forClass(Object[].class);
        verify(logger, org.mockito.Mockito.times(2)).log(eq(System.Logger.Level.INFO), anyString(), parameters.capture());
        assertEquals("subject=USER#2 bob", parameters.getAllValues().get(0)[5]);
    }

    @Test
    void auditNeutralizesControlCharactersInPrincipal() {
        System.Logger logger = mock(System.Logger.class);

        new SystemLoggerAudit(logger).publish(new AuditEvent(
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
        assertThrows(NullPointerException.class, () -> new SystemLoggerAudit(mock(System.Logger.class)).publish(null));
    }

    @Test
    void auditEventRequiresActionAndOutcome() {
        assertThrows(IllegalArgumentException.class,
                () -> new AuditEvent(1L, "alice", " ", null, AuditEvent.Outcome.ALLOWED));
        assertThrows(IllegalArgumentException.class, () -> new AuditEvent(1L, "alice", "A", null, null));
    }
}
