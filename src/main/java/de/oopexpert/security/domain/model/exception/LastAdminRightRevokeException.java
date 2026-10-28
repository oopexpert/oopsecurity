package de.oopexpert.security.domain.model.exception;

public final class LastAdminRightRevokeException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public LastAdminRightRevokeException() {
        super("Einem Benutzer, der als letzter Benutzer Administrationsrechte hat, "
                + "können diese Rechte nicht entzogen werden.");
    }
}
