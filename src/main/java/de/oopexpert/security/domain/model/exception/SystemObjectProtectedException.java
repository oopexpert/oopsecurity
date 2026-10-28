package de.oopexpert.security.domain.model.exception;

public final class SystemObjectProtectedException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public SystemObjectProtectedException(String name) {
        super("Das Systemobjekt '" + name + "' ist geschützt und kann so nicht geändert werden.");
    }
}