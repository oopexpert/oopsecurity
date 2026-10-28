package de.oopexpert.security.domain.model.exception;

public class SecurityDomainException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SecurityDomainException(String message) {
        super(message);
    }

    public SecurityDomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
