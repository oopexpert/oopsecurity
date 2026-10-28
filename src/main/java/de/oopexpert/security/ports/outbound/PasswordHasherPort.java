package de.oopexpert.security.ports.outbound;

public interface PasswordHasherPort {

    String hash(String rawPassword);

    boolean matches(String rawPassword, String encodedPassword);

    /** Gibt an, ob ein bestehender Hash nach aktuellen Parametern neu berechnet werden sollte. */
    default boolean needsRehash(String encodedPassword) {
        return false;
    }
}
