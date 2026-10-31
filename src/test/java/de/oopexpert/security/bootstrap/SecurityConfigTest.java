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
        assertEquals(5, config.loginFailureThreshold());
        assertEquals(java.time.Duration.ofMinutes(15), config.loginFailureWindow());
        assertEquals(java.time.Duration.ofMinutes(15), config.loginLockoutDuration());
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

    @Test
    void rejectsInvalidLoginLockoutConfiguration() {
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.defaults().withLoginFailureThreshold(0));
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.defaults().withLoginFailureWindow(java.time.Duration.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.defaults().withLoginLockoutDuration(java.time.Duration.ofSeconds(-1)));
    }

    @Test
    void loginConfigurationWithersPreserveValues() {
        SecurityConfig config = SecurityConfig.defaults()
                .withLoginFailureThreshold(3)
                .withLoginFailureWindow(java.time.Duration.ofMinutes(4))
                .withLoginLockoutDuration(java.time.Duration.ofMinutes(6));

        assertEquals(3, config.loginFailureThreshold());
        assertEquals(java.time.Duration.ofMinutes(4), config.loginFailureWindow());
        assertEquals(java.time.Duration.ofMinutes(6), config.loginLockoutDuration());
    }
}
