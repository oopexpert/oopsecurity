package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.target;
import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.AccessDeniedException;
import de.oopexpert.security.domain.model.exception.NotAuthenticatedException;
import de.oopexpert.security.domain.model.exception.PasswordChangeRequiredException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AccessGuardTest {

    private static final SecuredObjectId ROOT = target(1);

    private static final class GuardHarness {
        final SessionPort session = mock(SessionPort.class);
        final UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        final PermissionRepositoryPort permissionRepository = mock(PermissionRepositoryPort.class);
        final SecurityAccessPolicy policy = mock(SecurityAccessPolicy.class);
        final AuditPort audit = mock(AuditPort.class);
        final ClockPort clock = mock(ClockPort.class);
        final AccessGuard guard = new AccessGuard(session, userRepository, permissionRepository, policy, audit, clock);

        GuardHarness() {
            when(clock.currentTimeMillis()).thenReturn(5_000L);
        }

        User login(User user) {
            when(session.get()).thenReturn(Optional.of(new LoginSession(new UserId(user.getId()), user.getName(), 1L)));
            when(userRepository.findUserById(new UserId(user.getId()))).thenReturn(Optional.of(user));
            return user;
        }
    }

    @Test
    void authenticatedUserFailsWithoutSession() {
        GuardHarness h = new GuardHarness();
        when(h.session.get()).thenReturn(Optional.empty());

        assertThrows(NotAuthenticatedException.class, () -> h.guard.authenticatedUser());
    }

    @Test
    void authenticatedUserFailsWhenUserWasDeleted() {
        GuardHarness h = new GuardHarness();
        when(h.session.get()).thenReturn(Optional.of(new LoginSession(new UserId(1), "alice", 1L)));
        when(h.userRepository.findUserById(new UserId(1))).thenReturn(Optional.empty());

        assertThrows(NotAuthenticatedException.class, () -> h.guard.authenticatedUser());
    }

    @Test
    void authenticatedUserIgnoresPendingPasswordChange() {
        GuardHarness h = new GuardHarness();
        User alice = user(1, "alice");
        alice.requirePasswordChange();
        h.login(alice);

        assertSame(alice, h.guard.authenticatedUser());
    }

    @Test
    void principalFailsWhilePasswordChangeIsPending() {
        GuardHarness h = new GuardHarness();
        User alice = user(1, "alice");
        alice.requirePasswordChange();
        h.login(alice);

        assertThrows(PasswordChangeRequiredException.class, () -> h.guard.principal());
    }

    @Test
    void requireAllowsAndAuditsPermittedAction() {
        GuardHarness h = new GuardHarness();
        User alice = h.login(user(1, "alice"));
        when(h.policy.isPermitted(eq(alice), eq(SecurityAction.USER_CREATE), eq(ROOT), any(), any())).thenReturn(true);

        h.guard.require(SecurityAction.USER_CREATE, ROOT);

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertEquals("alice", event.getValue().principal());
        assertEquals("USER_CREATE", event.getValue().action());
        assertEquals(AuditEvent.Outcome.ALLOWED, event.getValue().outcome());
        assertEquals(5_000L, event.getValue().timestamp());
        assertTrue(event.getValue().target().contains("#1"));
    }

    @Test
    void requireThrowsAndAuditsDeniedAction() {
        GuardHarness h = new GuardHarness();
        h.login(user(1, "alice"));
        when(h.policy.isPermitted(any(), any(), any(), any(), any())).thenReturn(false);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> h.guard.require(SecurityAction.USER_DELETE, ROOT));

        assertTrue(exception.getMessage().contains("USER_DELETE"));
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertEquals(AuditEvent.Outcome.DENIED, event.getValue().outcome());
        assertEquals("alice", event.getValue().principal());
    }

    @Test
    void requireAdministratorChecksAdminStatusRatherThanActionPermission() {
        GuardHarness h = new GuardHarness();
        User alice = h.login(user(1, "alice"));
        when(h.policy.isAdministrator(eq(alice), eq(ROOT), any(), any())).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> h.guard.requireAdministrator(SecurityAction.USER_CLI_SESSIONS_REVOKE, ROOT));

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertEquals(AuditEvent.Outcome.DENIED, event.getValue().outcome());
        assertEquals("USER_CLI_SESSIONS_REVOKE", event.getValue().action());
    }

    @Test
    void requireWithoutLoginIsAuditedAsDeniedWithoutPrincipal() {
        GuardHarness h = new GuardHarness();
        when(h.session.get()).thenReturn(Optional.empty());

        assertThrows(NotAuthenticatedException.class, () -> h.guard.require(SecurityAction.USER_READ, ROOT));

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit).publish(event.capture());
        assertEquals(AuditEvent.Outcome.DENIED, event.getValue().outcome());
        assertEquals(null, event.getValue().principal());
        verifyNoInteractions(h.policy);
    }

    @Test
    void requireIsDeniedWhilePasswordChangeIsPending() {
        GuardHarness h = new GuardHarness();
        User alice = user(1, "alice");
        alice.requirePasswordChange();
        h.login(alice);

        assertThrows(PasswordChangeRequiredException.class,
                () -> h.guard.require(SecurityAction.USER_READ, ROOT));

        verify(h.audit).publish(any());
        verifyNoInteractions(h.policy);
    }

    @Test
    void isPermittedAnswersWithoutAuditOrException() {
        GuardHarness h = new GuardHarness();
        User alice = h.login(user(1, "alice"));
        when(h.userRepository.findAllGroups()).thenReturn(List.of());
        when(h.policy.isPermitted(eq(alice), eq(SecurityAction.USER_READ), eq(ROOT), any(), any())).thenReturn(true);

        assertTrue(h.guard.isPermitted(SecurityAction.USER_READ, ROOT));
        assertFalse(h.guard.isPermitted(SecurityAction.USER_DELETE, ROOT));

        verifyNoInteractions(h.audit);
    }

    @Test
    void isPermittedFailsWithoutLogin() {
        GuardHarness h = new GuardHarness();
        when(h.session.get()).thenReturn(Optional.empty());

        assertThrows(NotAuthenticatedException.class, () -> h.guard.isPermitted(SecurityAction.USER_READ, ROOT));
    }
}
