package de.oopexpert.security.domain.model.exception;

public final class NotAuthenticatedException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public NotAuthenticatedException() {
        super("Es ist kein Benutzer angemeldet.");
    }
}