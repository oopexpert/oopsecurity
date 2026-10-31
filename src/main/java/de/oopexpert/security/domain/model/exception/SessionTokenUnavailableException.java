package de.oopexpert.security.domain.model.exception;

public final class SessionTokenUnavailableException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public SessionTokenUnavailableException() {
        super("Der Widerruf von CLI-Sitzungstoken erfordert PostgreSQL-Speicherung.");
    }
}
