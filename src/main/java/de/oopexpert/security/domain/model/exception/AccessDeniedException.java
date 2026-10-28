package de.oopexpert.security.domain.model.exception;

public final class AccessDeniedException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public AccessDeniedException(String actionName) {
        super("Zugriff verweigert: Für die Aktion '" + actionName + "' fehlt die Berechtigung.");
    }
}