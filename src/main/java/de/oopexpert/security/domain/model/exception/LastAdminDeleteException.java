package de.oopexpert.security.domain.model.exception;

public final class LastAdminDeleteException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public LastAdminDeleteException() {
        super("Der letzte Administrator im System kann nicht gelöscht werden.");
    }
}
