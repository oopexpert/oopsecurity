package de.oopexpert.security.domain.model.exception;

public class DomainInvariantException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public DomainInvariantException(String message) {
        super(message);
    }
}
