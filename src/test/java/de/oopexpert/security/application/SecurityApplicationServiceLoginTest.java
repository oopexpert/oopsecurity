package de.oopexpert.security.application;

import static de.oopexpert.security.testsupport.TestFixtures.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.LoginCommand;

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

        LoginSession result = h.service.login(new LoginCommand("alice", "secret"));

        assertEquals(new UserId(1), result.userId());
        assertEquals("alice", result.username());
        assertTrue(result.loginTimestamp() > 0);
        ArgumentCaptor<LoginSession> stored = ArgumentCaptor.forClass(LoginSession.class);
        verify(h.session).set(stored.capture());
        assertEquals(result, stored.getValue());
    }

    @Test
    void loginFailsForUnknownUser() {
        ServiceHarness h = new ServiceHarness();

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("ghost", "secret")));

        verify(h.session, never()).set(any());
    }

    @Test
    void loginFailsForWrongPassword() {
        ServiceHarness h = new ServiceHarness();
        when(h.userRepository.findUserByUsername("alice")).thenReturn(Optional.of(user(1, "alice")));
        when(h.passwordHasher.matches("wrong", "hash-1")).thenReturn(false);

        assertThrows(LoginException.class, () -> h.service.login(new LoginCommand("alice", "wrong")));

        verify(h.session, never()).set(any());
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

        assertEquals(Optional.of(session), h.service.currentLogin());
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
