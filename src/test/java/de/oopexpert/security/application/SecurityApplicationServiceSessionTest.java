package de.oopexpert.security.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.view.RevokedUserCliSessionsView;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

class SecurityApplicationServiceSessionTest {

    @Test
    void revokesAllUserSessionsAndAuditsCountWithoutClearingCurrentSession() {
        ServiceHarness h = new ServiceHarness();
        User alice = new User(7, "alice", "hash");
        when(h.userRepository.findUserById(new UserId(7))).thenReturn(Optional.of(alice));
        when(h.sessionTokens.revokeAllForUser(new UserId(7))).thenReturn(2);

        RevokedUserCliSessionsView result = h.service.revokeUserCliSessions(
                new RevokeUserCliSessionsCommand(new UserId(7)));

        assertEquals(new UserId(7), result.userId());
        assertEquals(2, result.revokedCount());
        verify(h.guard).requireAdministrator(SecurityAction.USER_CLI_SESSIONS_REVOKE, h.rootTarget);
        verify(h.sessionTokens).revokeAllForUser(new UserId(7));
        verify(h.session, never()).clear();
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertEquals(AuditEvent.Outcome.SUCCESS, event.getValue().outcome());
        assertEquals("USER_CLI_SESSIONS_REVOKE", event.getValue().action());
        assertEquals("User#7; revokedCount=2", event.getValue().target());
    }

    @Test
    void unknownUserIsAuditedAndDoesNotTouchTokenStore() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findUserById(new UserId(404))).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> h.service.revokeUserCliSessions(
                new RevokeUserCliSessionsCommand(new UserId(404))));

        verify(h.sessionTokens, never()).revokeAllForUser(new UserId(404));
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertEquals(AuditEvent.Outcome.FAILURE, event.getValue().outcome());
        assertEquals("User#404", event.getValue().target());
    }
}
