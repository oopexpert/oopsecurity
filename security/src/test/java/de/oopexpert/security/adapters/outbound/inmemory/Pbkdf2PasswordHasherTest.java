package de.oopexpert.security.adapters.outbound.inmemory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class Pbkdf2PasswordHasherTest {

    @Test
    void hashedPasswordMatchesOriginal() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        String hash = hasher.hash("secret");

        assertTrue(hasher.matches("secret", hash));
    }

    @Test
    void hashedPasswordDoesNotMatchOtherPassword() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertFalse(hasher.matches("other", hasher.hash("secret")));
    }

    @Test
    void hashDoesNotContainPlainPassword() {
        assertFalse(new Pbkdf2PasswordHasher().hash("secret").contains("secret"));
    }

    @Test
    void hashUsesRandomSalt() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertNotEquals(hasher.hash("secret"), hasher.hash("secret"));
    }

    @Test
    void hashHasExpectedFormat() {
        String[] parts = new Pbkdf2PasswordHasher().hash("secret").split("\\$");

        assertEquals(4, parts.length);
        assertEquals("pbkdf2", parts[0]);
    }

    @Test
    void hashRejectsBlankPassword() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertThrows(IllegalArgumentException.class, () -> hasher.hash(null));
        assertThrows(IllegalArgumentException.class, () -> hasher.hash("  "));
    }

    @Test
    void matchesRejectsNullArguments() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertFalse(hasher.matches(null, "pbkdf2$1$AA==$AA=="));
        assertFalse(hasher.matches("secret", null));
    }

    @Test
    void matchesRejectsMalformedHashes() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertFalse(hasher.matches("secret", "plain"));
        assertFalse(hasher.matches("secret", "other$1$AA==$AA=="));
        assertFalse(hasher.matches("secret", "pbkdf2$notanumber$AA==$AA=="));
        assertFalse(hasher.matches("secret", "pbkdf2$1000$%%%$AA=="));
    }

    @Test
    void hashUsesCurrentIterationCount() {
        assertTrue(new Pbkdf2PasswordHasher().hash("secret").startsWith("pbkdf2$600000$"));
    }

    @Test
    void freshHashNeedsNoRehash() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertFalse(hasher.needsRehash(hasher.hash("secret")));
    }

    @Test
    void hashWithFewerIterationsNeedsRehash() {
        assertTrue(new Pbkdf2PasswordHasher().needsRehash("pbkdf2$120000$c2FsdA==$a2V5"));
    }

    @Test
    void needsRehashIgnoresUnknownFormats() {
        Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

        assertFalse(hasher.needsRehash(null));
        assertFalse(hasher.needsRehash("garbage"));
        assertFalse(hasher.needsRehash("pbkdf2$abc$c2FsdA==$a2V5"));
        assertFalse(hasher.needsRehash("other$1$c2FsdA==$a2V5"));
    }

    @Test
    void doesNotMatchHashWithExcessiveIterationCount() {
        assertFalse(new Pbkdf2PasswordHasher().matches("secret", "pbkdf2$2000000000$c2FsdA==$a2V5"));
        assertFalse(new Pbkdf2PasswordHasher().matches("secret", "pbkdf2$0$c2FsdA==$a2V5"));
        assertFalse(new Pbkdf2PasswordHasher().matches("secret", "pbkdf2$-5$c2FsdA==$a2V5"));
    }
}
