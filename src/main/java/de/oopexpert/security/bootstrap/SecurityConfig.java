package de.oopexpert.security.bootstrap;

import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;

import java.time.Duration;
import javax.sql.DataSource;

/**
 * Konfiguration der Verdrahtung.
 *
 * @param initialAdminPassword Initialpasswort des Seed-Administrators; {@code null} erzeugt ein Zufallspasswort.
 *                             Es gilt nur, wenn der Administrator neu angelegt wird, und muss beim ersten Login
 *                             geaendert werden.
 * @param passwordHasher       alternative Passwort-Hash-Implementierung; {@code null} verwendet PBKDF2
 * @param businessObjectResolver Resolver der Consumer-Anwendung fuer externe Business-Objekte; {@code null}
 *                               verwendet einen Resolver, der keine externen Objekte kennt
 * @param dataSource              optionale JDBC-Datenquelle; {@code null} verwendet In-Memory-Speicher
 */
public record SecurityConfig(
        String initialAdminPassword,
        PasswordHasherPort passwordHasher,
        BusinessObjectResolverPort businessObjectResolver,
        DataSource dataSource,
        int loginFailureThreshold,
        Duration loginFailureWindow,
        Duration loginLockoutDuration) {

    public SecurityConfig(String initialAdminPassword, PasswordHasherPort passwordHasher) {
        this(initialAdminPassword, passwordHasher, null, null, 5, Duration.ofMinutes(15), Duration.ofMinutes(15));
    }

    public SecurityConfig(
            String initialAdminPassword,
            PasswordHasherPort passwordHasher,
            BusinessObjectResolverPort businessObjectResolver) {
        this(initialAdminPassword, passwordHasher, businessObjectResolver, null,
                5, Duration.ofMinutes(15), Duration.ofMinutes(15));
    }

    public SecurityConfig(
            String initialAdminPassword,
            PasswordHasherPort passwordHasher,
            BusinessObjectResolverPort businessObjectResolver,
            DataSource dataSource) {
        this(initialAdminPassword, passwordHasher, businessObjectResolver, dataSource,
                5, Duration.ofMinutes(15), Duration.ofMinutes(15));
    }

    public SecurityConfig {
        if (initialAdminPassword != null && initialAdminPassword.isBlank()) {
            throw new IllegalArgumentException("initialAdminPassword must not be blank");
        }
        if (loginFailureThreshold <= 0) {
            throw new IllegalArgumentException("loginFailureThreshold must be positive");
        }
        if (loginFailureWindow == null || loginFailureWindow.isZero() || loginFailureWindow.isNegative()) {
            throw new IllegalArgumentException("loginFailureWindow must be positive");
        }
        if (loginLockoutDuration == null || loginLockoutDuration.isZero() || loginLockoutDuration.isNegative()) {
            throw new IllegalArgumentException("loginLockoutDuration must be positive");
        }
    }

    public static SecurityConfig defaults() {
        return new SecurityConfig(null, null, null, null, 5, Duration.ofMinutes(15), Duration.ofMinutes(15));
    }

    public SecurityConfig withInitialAdminPassword(String password) {
        return new SecurityConfig(password, passwordHasher, businessObjectResolver, dataSource,
                loginFailureThreshold, loginFailureWindow, loginLockoutDuration);
    }

    public SecurityConfig withPasswordHasher(PasswordHasherPort hasher) {
        return new SecurityConfig(initialAdminPassword, hasher, businessObjectResolver, dataSource,
                loginFailureThreshold, loginFailureWindow, loginLockoutDuration);
    }

    public SecurityConfig withBusinessObjectResolver(BusinessObjectResolverPort resolver) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, resolver, dataSource,
                loginFailureThreshold, loginFailureWindow, loginLockoutDuration);
    }

    public SecurityConfig withDataSource(DataSource source) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, businessObjectResolver, source,
                loginFailureThreshold, loginFailureWindow, loginLockoutDuration);
    }

    public SecurityConfig withDataSource(DataSource source, BusinessObjectResolverPort resolver) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, resolver, source,
                loginFailureThreshold, loginFailureWindow, loginLockoutDuration);
    }

    public SecurityConfig withLoginFailureThreshold(int threshold) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, businessObjectResolver, dataSource,
                threshold, loginFailureWindow, loginLockoutDuration);
    }

    public SecurityConfig withLoginFailureWindow(Duration window) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, businessObjectResolver, dataSource,
                loginFailureThreshold, window, loginLockoutDuration);
    }

    public SecurityConfig withLoginLockoutDuration(Duration duration) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, businessObjectResolver, dataSource,
                loginFailureThreshold, loginFailureWindow, duration);
    }
}
