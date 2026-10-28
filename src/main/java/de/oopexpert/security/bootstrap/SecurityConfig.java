package de.oopexpert.security.bootstrap;

import de.oopexpert.security.ports.outbound.PasswordHasherPort;

/**
 * Konfiguration der Verdrahtung.
 *
 * @param initialAdminPassword Initialpasswort des Seed-Administrators; {@code null} erzeugt ein Zufallspasswort.
 *                             Es gilt nur, wenn der Administrator neu angelegt wird, und muss beim ersten Login
 *                             geaendert werden.
 * @param passwordHasher       alternative Passwort-Hash-Implementierung; {@code null} verwendet PBKDF2
 */
public record SecurityConfig(String initialAdminPassword, PasswordHasherPort passwordHasher) {

    public SecurityConfig {
        if (initialAdminPassword != null && initialAdminPassword.isBlank()) {
            throw new IllegalArgumentException("initialAdminPassword must not be blank");
        }
    }

    public static SecurityConfig defaults() {
        return new SecurityConfig(null, null);
    }

    public SecurityConfig withInitialAdminPassword(String password) {
        return new SecurityConfig(password, passwordHasher);
    }

    public SecurityConfig withPasswordHasher(PasswordHasherPort hasher) {
        return new SecurityConfig(initialAdminPassword, hasher);
    }
}