package de.oopexpert.security.testsupport;

import de.oopexpert.security.ports.outbound.PasswordHasherPort;

/**
 * Schneller, unsicherer Hasher nur fuer Tests, damit End-to-End-Tests nicht an PBKDF2 haengen.
 */
public final class FastPasswordHasher implements PasswordHasherPort {

    @Override
    public String hash(String rawPassword) {
        return "fast$" + rawPassword;
    }

    @Override
    public boolean matches(String rawPassword, String encodedPassword) {
        return rawPassword != null && encodedPassword != null && encodedPassword.equals("fast$" + rawPassword);
    }
}