package de.oopexpert.security.bootstrap;

import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;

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
        DataSource dataSource) {

    public SecurityConfig(String initialAdminPassword, PasswordHasherPort passwordHasher) {
        this(initialAdminPassword, passwordHasher, null, null);
    }

    public SecurityConfig(
            String initialAdminPassword,
            PasswordHasherPort passwordHasher,
            BusinessObjectResolverPort businessObjectResolver) {
        this(initialAdminPassword, passwordHasher, businessObjectResolver, null);
    }

    public SecurityConfig {
        if (initialAdminPassword != null && initialAdminPassword.isBlank()) {
            throw new IllegalArgumentException("initialAdminPassword must not be blank");
        }
    }

    public static SecurityConfig defaults() {
        return new SecurityConfig(null, null, null, null);
    }

    public SecurityConfig withInitialAdminPassword(String password) {
        return new SecurityConfig(password, passwordHasher, businessObjectResolver, dataSource);
    }

    public SecurityConfig withPasswordHasher(PasswordHasherPort hasher) {
        return new SecurityConfig(initialAdminPassword, hasher, businessObjectResolver, dataSource);
    }

    public SecurityConfig withBusinessObjectResolver(BusinessObjectResolverPort resolver) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, resolver, dataSource);
    }

    public SecurityConfig withDataSource(DataSource source) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, businessObjectResolver, source);
    }

    public SecurityConfig withDataSource(DataSource source, BusinessObjectResolverPort resolver) {
        return new SecurityConfig(initialAdminPassword, passwordHasher, resolver, source);
    }
}
