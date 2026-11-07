package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.view.LoginSessionView;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityApplicationServiceLoginTest {

    @Test
    void loginStoresAndReturnsSession() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(alice));
        when(h.passwordHasher.matches("secret", "hash-1")).thenReturn(true);

        LoginSessionView result = h.service.login(new LoginCommand("alice", "secret"));

        assertEquals(new UserId(1), result.userId());
        assertEquals("alice", result.username());
        assertTrue(result.loginTimestamp() > 0);
        ArgumentCaptor<LoginSession> stored = ArgumentCaptor.forClass(LoginSession.class);
        verify(h.session).set(stored.capture());
        assertEquals(new LoginSession(result.userId(), result.username(), result.loginTimestamp()), stored.getValue());
        verify(h.loginAttempts).reset(new UserId(1));
    }

    @Test
    void loginFailsForUnknownUser() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("ghost", "secret")));

        verify(h.session, never()).set(any());
        verifyNoInteractions(h.loginAttempts);
    }

    @Test
    void loginFailsForWrongPassword() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(user(1, "alice")));
        when(h.passwordHasher.matches("wrong", "hash-1")).thenReturn(false);

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("alice", "wrong")));

        verify(h.session, never()).set(any());
        verify(h.loginAttempts).recordFailure(new UserId(1), 1_000L,
                java.time.Duration.ofMinutes(15).toMillis(), 5, java.time.Duration.ofMinutes(15).toMillis());
    }

    @Test
    void lockedAccountUsesDummyHashAndDoesNotIncrementFailureCount() {
        ServiceHarness h = new ServiceHarness();
        User alice = user(1, "alice");
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(alice));
        when(h.loginAttempts.isLocked(new UserId(1), 1_000L)).thenReturn(true);
        when(h.passwordHasher.hash(org.mockito.ArgumentMatchers.anyString())).thenReturn("dummy-hash");
        when(h.passwordHasher.matches("secret", "dummy-hash")).thenReturn(false);

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("alice", "secret")));

        verify(h.passwordHasher).matches("secret", "dummy-hash");
        verify(h.passwordHasher, never()).matches("secret", "hash-1");
        verify(h.loginAttempts, never()).recordFailure(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void loginRejectsNullCommand() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(NullPointerException.class, () -> h.service.login(null));
    }

    @Test
    void currentLoginReturnsSessionFromPort() {
        ServiceHarness h = new ServiceHarness();
        LoginSession session = new LoginSession(new UserId(1), "alice", 10L);
        when(h.session.get()).thenReturn(Optional.of(session));

        assertEquals(Optional.of(new LoginSessionView(session.userId(), session.username(), session.loginTimestamp())),
                h.service.currentLogin());
    }

    @Test
    void currentLoginIsEmptyWithoutSession() {
        ServiceHarness h = new ServiceHarness();
        when(h.session.get()).thenReturn(Optional.empty());

        assertTrue(h.service.currentLogin().isEmpty());
    }

    @Test
    void logoutClearsSession() {
        ServiceHarness h = new ServiceHarness();

        h.service.logout();

        verify(h.session).clear();
    }
}
