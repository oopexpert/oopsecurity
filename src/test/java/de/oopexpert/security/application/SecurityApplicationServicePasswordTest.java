package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.exception.NotAuthenticatedException;
import de.oopexpert.security.domain.model.exception.ValidationException;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityApplicationServicePasswordTest {

    // ---- changeOwnPassword ----

    @Test
    void changeOwnPasswordStoresNewHashAndClearsPendingChange() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        alice.requirePasswordChange();
        when(h.guard.authenticatedUser()).thenReturn(alice);
        when(h.passwordHasher.matches("old-secret", "hash-1")).thenReturn(true);
        when(h.passwordHasher.hash("new-secret-1")).thenReturn("new-hash");

        h.service.changeOwnPassword(new ChangeOwnPasswordCommand("old-secret", "new-secret-1"));

        assertEquals("new-hash", alice.getPasswordHash());
        assertFalse(alice.isPasswordChangeRequired());
        verify(h.userValidation).validatePassword("new-secret-1");
        verify(h.userRepository).save(alice);
        assertAudit(h, "CHANGE_OWN_PASSWORD", AuditEvent.Outcome.SUCCESS);
    }

    @Test
    void changeOwnPasswordRejectsWrongOldPassword() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.guard.authenticatedUser()).thenReturn(alice);
        when(h.passwordHasher.matches("wrong", "hash-1")).thenReturn(false);

        assertThrows(ValidationException.class,
                () -> h.service.changeOwnPassword(new ChangeOwnPasswordCommand("wrong", "new-secret-1")));

        assertEquals("hash-1", alice.getPasswordHash());
        verify(h.userRepository, never()).save(any());
        assertAudit(h, "CHANGE_OWN_PASSWORD", AuditEvent.Outcome.FAILURE);
    }

    @Test
    void changeOwnPasswordRejectsMissingOldPassword() {
        ServiceHarness h = new ServiceHarness();
        when(h.guard.authenticatedUser()).thenReturn(user(1, "alice"));

        assertThrows(ValidationException.class,
                () -> h.service.changeOwnPassword(new ChangeOwnPasswordCommand(null, "new-secret-1")));
    }

    @Test
    void changeOwnPasswordRejectsUnchangedPassword() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.guard.authenticatedUser()).thenReturn(alice);
        when(h.passwordHasher.matches("same-secret-1", "hash-1")).thenReturn(true);

        assertThrows(ValidationException.class,
                () -> h.service.changeOwnPassword(new ChangeOwnPasswordCommand("same-secret-1", "same-secret-1")));

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void changeOwnPasswordStopsOnInvalidNewPassword() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.guard.authenticatedUser()).thenReturn(alice);
        when(h.passwordHasher.matches("old-secret", "hash-1")).thenReturn(true);
        doThrow(new ValidationException(Map.of("passwort", "zu kurz")))
                .when(h.userValidation).validatePassword("x");

        assertThrows(ValidationException.class,
                () -> h.service.changeOwnPassword(new ChangeOwnPasswordCommand("old-secret", "x")));

        verify(h.userRepository, never()).save(any());
    }

    @Test
    void changeOwnPasswordRequiresLogin() {
        ServiceHarness h = new ServiceHarness();
        when(h.guard.authenticatedUser()).thenThrow(new NotAuthenticatedException());

        assertThrows(NotAuthenticatedException.class,
                () -> h.service.changeOwnPassword(new ChangeOwnPasswordCommand("a", "b")));
    }

    @Test
    void changeOwnPasswordRejectsNullCommand() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NullPointerException.class, () -> h.service.changeOwnPassword(null));
    }

    // ---- login: Audit, Zeitverhalten, Rehash ----

    @Test
    void successfulLoginIsAuditedAndUsesClock() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(user(1, "alice")));
        when(h.passwordHasher.matches("secret", "hash-1")).thenReturn(true);

        assertEquals(1_000L, h.service.login(new LoginCommand("alice", "secret")).loginTimestamp());

        assertAudit(h, "LOGIN", AuditEvent.Outcome.SUCCESS);
    }

    @Test
    void failedLoginIsAuditedWithAttemptedUsername() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(user(1, "alice")));

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("alice", "wrong")));

        assertAudit(h, "LOGIN", AuditEvent.Outcome.FAILURE);
    }

    @Test
    void unknownUserStillTriggersAPasswordComparison() {
        ServiceHarness h = new ServiceHarness();
        when(h.passwordHasher.hash(any())).thenReturn("dummy-hash");
        when(h.passwordHasher.matches("secret", "dummy-hash")).thenReturn(true);

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("ghost", "secret")));

        verify(h.passwordHasher).matches("secret", "dummy-hash");
        verify(h.session, never()).set(any());
    }

    @Test
    void loginRehashesOutdatedHash() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(alice));
        when(h.passwordHasher.matches("secret", "hash-1")).thenReturn(true);
        when(h.passwordHasher.needsRehash("hash-1")).thenReturn(true);
        when(h.passwordHasher.hash("secret")).thenReturn("fresh-hash");

        h.service.login(new LoginCommand("alice", "secret"));

        assertEquals("fresh-hash", alice.getPasswordHash());
        verify(h.userRepository).save(alice);
    }

    @Test
    void loginKeepsCurrentHash() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(alice));
        when(h.passwordHasher.matches("secret", "hash-1")).thenReturn(true);

        h.service.login(new LoginCommand("alice", "secret"));

        assertTrue(alice.getPasswordHash().equals("hash-1"));
        verify(h.userRepository, never()).save(any());
    }

    private static void assertAudit(ServiceHarness h, String action, AuditEvent.Outcome outcome) {
        ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
        verify(h.audit, atLeastOnce()).publish(events.capture());
        List<AuditEvent> recorded = events.getAllValues();
        assertTrue(recorded.stream().anyMatch(event -> event.action().equals(action) && event.outcome() == outcome),
                recorded.toString());
        assertTrue(recorded.stream().noneMatch(event -> String.valueOf(event).contains("secret")),
                "audit must not contain passwords");
    }
}
