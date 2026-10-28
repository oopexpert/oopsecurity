package de.oopexpert.security.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.oopexpert.security.testsupport.FastPasswordHasher;

import org.junit.jupiter.api.Test;

class SecurityConfigTest {

    @Test
    void defaultsHaveNoPasswordAndNoHasher() {
        SecurityConfig config = SecurityConfig.defaults();

        assertNull(config.initialAdminPassword());
        assertNull(config.passwordHasher());
    }

    @Test
    void rejectsBlankInitialPassword() {
        assertThrows(IllegalArgumentException.class, () -> SecurityConfig.defaults().withInitialAdminPassword(" "));
    }

    @Test
    void withersKeepOtherValues() {
        FastPasswordHasher hasher = new FastPasswordHasher();

        SecurityConfig config = SecurityConfig.defaults()
                .withInitialAdminPassword("initial-secret")
                .withPasswordHasher(hasher);

        assertEquals("initial-secret", config.initialAdminPassword());
        assertSame(hasher, config.passwordHasher());
    }
}