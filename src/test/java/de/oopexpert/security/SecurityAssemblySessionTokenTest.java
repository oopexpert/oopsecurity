package de.oopexpert.security;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.testsupport.FastPasswordHasher;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityAssemblySessionTokenTest {

    private static final String INITIAL_PASSWORD = "Initial-Passwort-1";

    @Test
    void inMemoryAssemblyProvidesSessionTokenPortAndAuthenticatesOnAnotherThread() throws Exception {
        SecurityAssembly assembly = assembly();
        SessionTokenPort tokens = assembly.sessionTokens().orElseThrow();
        FutureTask<String> loginTask = new FutureTask<>(() -> {
            assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
            String issuedToken = tokens.issueToken(Duration.ofMinutes(5));
            assembly.useCase().logout();
            assertFalse(tokens.authenticate(null));
            return issuedToken;
        });
        new Thread(loginTask).start();
        String token = loginTask.get();

        assertTrue(assembly.withAuthenticatedSession(token) == assembly);
        assertEquals(SecurityDefaults.ADMIN_USERNAME, assembly.useCase().currentLogin().orElseThrow().username());
        assembly.useCase().logout();
        assertFalse(tokens.authenticate(null));
    }

    @Test
    void invalidTokenClearsStaleThreadContextAndNullAuthenticationDoesNotRevoke() {
        SecurityAssembly assembly = assembly();
        SessionTokenPort tokens = assembly.sessionTokens().orElseThrow();
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        String token = tokens.issueToken(Duration.ofMinutes(5));

        assertFalse(tokens.authenticate(null));
        assertTrue(tokens.currentToken().isEmpty());
        assertTrue(assembly.useCase().currentLogin().isEmpty());
        assertTrue(tokens.authenticate(token));
        assertThrows(IllegalStateException.class, () -> assembly.withAuthenticatedSession("invalid-token"));
        assertTrue(assembly.useCase().currentLogin().isEmpty());
        assertTrue(tokens.currentToken().isEmpty());
        assertTrue(tokens.authenticate(token));
    }

    @Test
    void logoutSessionTokenRevokesOnlyCurrentTokenAndLeavesOtherSessionsActive() {
        SecurityAssembly assembly = assembly();
        SessionTokenPort tokens = assembly.sessionTokens().orElseThrow();
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        String first = tokens.issueToken(Duration.ofMinutes(5));
        String second = tokens.issueToken(Duration.ofMinutes(5));
        String third = tokens.issueToken(Duration.ofMinutes(5));

        assertTrue(tokens.authenticate(first));
        assembly.logoutSessionToken();
        assertFalse(tokens.authenticate(first));
        assertTrue(tokens.authenticate(second));
        assembly.logoutSessionToken();
        assertFalse(tokens.authenticate(second));
        assertTrue(tokens.authenticate(third));
        assembly.useCase().logout();
    }

    @Test
    void withAuthenticatedSessionFailsClosedForExpiredAndUnknownTokens() throws Exception {
        SecurityAssembly assembly = assembly();
        SessionTokenPort tokens = assembly.sessionTokens().orElseThrow();
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
        String expired = tokens.issueToken(Duration.ofMillis(1));
        assembly.useCase().logout();
        Thread.sleep(20);

        assertThrows(IllegalStateException.class, () -> assembly.withAuthenticatedSession(expired));
        assertThrows(IllegalStateException.class, () -> assembly.withAuthenticatedSession("unknown"));
        assertTrue(assembly.useCase().currentLogin().isEmpty());
    }

    private static SecurityAssembly assembly() {
        return SecurityAssembly.create(SecurityConfig.defaults()
                .withPasswordHasher(new FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD));
    }
}
