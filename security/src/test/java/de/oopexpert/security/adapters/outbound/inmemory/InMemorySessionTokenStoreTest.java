package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.UserId;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemorySessionTokenStoreTest {

    @Test
    void issuesOpaqueRandomTokensAndStoresOnlyTheirDigestAndSessionMetadata() throws Exception {
        Fixture fixture = new Fixture();
        fixture.login(1, "alice");

        String first = fixture.tokens.issueToken(Duration.ofMinutes(5));
        String second = fixture.tokens.issueToken(Duration.ofMinutes(5));
        Map<?, ?> records = records(fixture.tokens);

        assertTrue(first.matches("[A-Za-z0-9_-]{43}"));
        assertNotEquals(first, second);
        assertEquals(2, records.size());
        assertTrue(records.containsKey(hash(first)));
        assertFalse(records.containsKey(first));
        Object record = records.get(hash(first));
        assertNotNull(record);
        assertEquals(new UserId(1), invoke(record, "userId"));
        assertTrue((long) invoke(record, "expiresAtMillis") > System.currentTimeMillis());
        assertFalse(record.toString().contains(first));
    }

    @Test
    void requiresLoggedInUserAndPositiveRepresentableLifetime() {
        Fixture fixture = new Fixture();

        assertThrows(IllegalStateException.class, () -> fixture.tokens.issueToken(Duration.ofMinutes(1)));
        fixture.login(1, "alice");
        assertThrows(IllegalArgumentException.class, () -> fixture.tokens.issueToken(Duration.ZERO));
        assertNotNull(fixture.tokens.issueToken(Duration.ofNanos(1)));
        assertThrows(NullPointerException.class, () -> fixture.tokens.issueToken(null));
    }

    @Test
    void authenticatesOnlyLiveTokensAndCleansUpInvalidAndExpiredTokens() throws Exception {
        Fixture fixture = new Fixture();
        fixture.login(1, "alice");
        String expired = fixture.tokens.issueToken(Duration.ofMillis(1));
        Thread.sleep(20);
        assertFalse(fixture.tokens.authenticate(expired));
        assertTrue(fixture.session.get().isEmpty());
        assertTrue(fixture.tokens.currentToken().isEmpty());
        assertFalse(records(fixture.tokens).containsKey(hash(expired)));

        fixture.login(1, "alice");
        String active = fixture.tokens.issueToken(Duration.ofMinutes(1));
        assertTrue(fixture.tokens.authenticate(active));
        assertEquals("alice", fixture.session.get().orElseThrow().username());
        assertFalse(fixture.tokens.authenticate("not-a-valid-token"));
        assertTrue(fixture.session.get().isEmpty());
        assertTrue(fixture.tokens.currentToken().isEmpty());
        assertFalse(fixture.tokens.authenticate(null));
    }

    @Test
    void prunesExpiredTokensOpportunisticallyWhenOtherTokensAreIssued() throws Exception {
        Fixture fixture = new Fixture();
        fixture.login(1, "alice");
        String expired = fixture.tokens.issueToken(Duration.ofMillis(1));
        Thread.sleep(20);

        String active = fixture.tokens.issueToken(Duration.ofMinutes(1));

        Map<?, ?> records = records(fixture.tokens);
        assertEquals(1, records.size());
        assertFalse(records.containsKey(hash(expired)));
        assertTrue(records.containsKey(hash(active)));
    }

    @Test
    void revokeRemovesOnlyTheRequestedTokenAndOnlyClearsItsCurrentThreadContext() {
        Fixture fixture = new Fixture();
        fixture.login(1, "alice");
        String revoked = fixture.tokens.issueToken(Duration.ofMinutes(1));
        String retained = fixture.tokens.issueToken(Duration.ofMinutes(1));

        fixture.tokens.authenticate(retained);
        fixture.tokens.revoke(revoked);

        assertEquals(retained, fixture.tokens.currentToken().orElseThrow());
        assertEquals("alice", fixture.session.get().orElseThrow().username());
        assertFalse(fixture.tokens.authenticate(revoked));
        assertTrue(fixture.tokens.authenticate(retained));
        fixture.tokens.revoke(retained);
        assertTrue(fixture.tokens.currentToken().isEmpty());
        assertTrue(fixture.session.get().isEmpty());
    }

    @Test
    void revokeAllRemovesAllTokensForOnlyTheSpecifiedUser() {
        Fixture fixture = new Fixture();
        fixture.login(1, "alice");
        String aliceFirst = fixture.tokens.issueToken(Duration.ofMinutes(1));
        String aliceSecond = fixture.tokens.issueToken(Duration.ofMinutes(1));
        fixture.login(2, "bob");
        String bob = fixture.tokens.issueToken(Duration.ofMinutes(1));

        assertEquals(2, fixture.tokens.revokeAllForUser(new UserId(1)));
        assertEquals(0, fixture.tokens.revokeAllForUser(new UserId(1)));
        assertFalse(fixture.tokens.authenticate(aliceFirst));
        assertFalse(fixture.tokens.authenticate(aliceSecond));
        assertTrue(fixture.tokens.authenticate(bob));
    }

    @Test
    void currentTokenIsIsolatedPerThread() throws Exception {
        Fixture fixture = new Fixture();
        fixture.login(1, "alice");
        String currentThreadToken = fixture.tokens.issueToken(Duration.ofMinutes(1));
        String otherThreadToken = fixture.tokens.issueToken(Duration.ofMinutes(1));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> authenticated = executor.submit(() -> {
                if (fixture.tokens.currentToken().isPresent()) {
                    return false;
                }
                boolean success = fixture.tokens.authenticate(currentThreadToken);
                return success && fixture.tokens.currentToken().orElseThrow().equals(currentThreadToken);
            });
            assertTrue(authenticated.get());
            assertEquals(otherThreadToken, fixture.tokens.currentToken().orElseThrow());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentIssueAuthenticateAndRevokeKeepRegistryConsistent() throws Exception {
        Fixture fixture = new Fixture();
        int count = 40;
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        Set<String> issued = ConcurrentHashMap.newKeySet();
        try {
            Future<?>[] tasks = new Future<?>[count];
            for (int i = 0; i < count; i++) {
                tasks[i] = executor.submit(() -> {
                    start.await();
                    fixture.login(1, "alice");
                    String token = fixture.tokens.issueToken(Duration.ofMinutes(1));
                    issued.add(token);
                    assertTrue(fixture.tokens.authenticate(token));
                    fixture.tokens.revoke(token);
                    return null;
                });
            }
            start.countDown();
            for (Future<?> task : tasks) {
                task.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(count, issued.size());
        assertTrue(records(fixture.tokens).isEmpty());
    }

    private static Map<?, ?> records(InMemorySessionTokenStore store) throws Exception {
        Field field = InMemorySessionTokenStore.class.getDeclaredField("tokens");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(store);
    }

    private static String hash(String token) throws Exception {
        return java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static Object invoke(Object target, String method) throws Exception {
        java.lang.reflect.Method accessor = target.getClass().getDeclaredMethod(method);
        accessor.setAccessible(true);
        return accessor.invoke(target);
    }

    private static final class Fixture {
        private final InMemorySecurityDatabase database = new InMemorySecurityDatabase();
        private final InMemoryUserRepository users = new InMemoryUserRepository(database);
        private final InMemorySession session = new InMemorySession();
        private final InMemorySessionTokenStore tokens = new InMemorySessionTokenStore(session, users);

        private Fixture() {
            users.save(new User(1, "alice", "password-hash"));
            users.save(new User(2, "bob", "password-hash"));
        }

        private void login(long userId, String username) {
            session.set(new LoginSession(new UserId(userId), username, System.currentTimeMillis()));
        }
    }
}
