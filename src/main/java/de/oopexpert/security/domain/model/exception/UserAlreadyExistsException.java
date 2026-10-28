package de.oopexpert.security.domain.model.exception;

public final class UserAlreadyExistsException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    private final String username;

    public UserAlreadyExistsException(String username) {
        super("Ein Benutzer mit dem Namen '" + username + "' existiert schon.");
        this.username = username;
    }

    public String getUsername() {
        return username;
    }
}
