package de.oopexpert.security.domain.model.exception;

public final class LoginException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public LoginException() {
        super("Die Anmeldung ist fehlgeschlagen.");
    }
}
