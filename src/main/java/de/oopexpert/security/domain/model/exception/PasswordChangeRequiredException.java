package de.oopexpert.security.domain.model.exception;

public final class PasswordChangeRequiredException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public PasswordChangeRequiredException() {
        super("Das Passwort muss zuerst geändert werden.");
    }
}