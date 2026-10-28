package de.oopexpert.security.domain.model.exception;

public final class NotFoundException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String entity, Object id) {
        super(entity + " mit der ID '" + id + "' wurde nicht gefunden.");
    }
}
