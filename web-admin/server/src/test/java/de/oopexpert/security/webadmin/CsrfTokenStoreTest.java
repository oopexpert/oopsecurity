package de.oopexpert.security.webadmin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsrfTokenStoreTest {
    @Test
    void expiresTokensAndRemovesEmptySession() {
        CsrfTokenStore store = new CsrfTokenStore();
        assertTrue(store.register("session-hash", "csrf-hash", 100, 10));

        assertFalse(store.contains("session-hash", "csrf-hash", 100));
        assertTrue(store.register("session-hash", "new-csrf-hash", 200, 101));
        assertFalse(store.contains("session-hash", "new-csrf-hash", 200));
    }

    @Test
    void capacityDoesNotEvictPreviouslyRegisteredTokens() {
        CsrfTokenStore store = new CsrfTokenStore();
        for (int index = 0; index < 16; index++) {
            assertTrue(store.register("session-hash", "csrf-" + index, 1_000, 10));
        }

        assertFalse(store.register("session-hash", "csrf-over-capacity", 1_000, 10));
        for (int index = 0; index < 16; index++) {
            assertTrue(store.contains("session-hash", "csrf-" + index, 10));
        }
    }

    @Test
    void logoutAndResetCanRemoveAllSessionTokens() {
        CsrfTokenStore store = new CsrfTokenStore();
        store.register("session-a", "csrf-a", 1_000, 10);
        store.register("session-b", "csrf-b", 1_000, 10);

        store.removeSession("session-a");
        assertFalse(store.contains("session-a", "csrf-a", 10));
        assertTrue(store.contains("session-b", "csrf-b", 10));

        store.clear();
        assertFalse(store.contains("session-b", "csrf-b", 10));
    }
}
