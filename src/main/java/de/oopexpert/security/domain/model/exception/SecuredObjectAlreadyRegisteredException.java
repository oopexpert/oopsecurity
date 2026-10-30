package de.oopexpert.security.domain.model.exception;

public final class SecuredObjectAlreadyRegisteredException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public SecuredObjectAlreadyRegisteredException(Object id) {
        super("Ein geschütztes Objekt mit der ID '" + id + "' ist bereits registriert.");
    }
}
