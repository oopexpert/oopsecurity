package de.oopexpert.security.domain.model.exception;

public final class PrivilegeEscalationException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public PrivilegeEscalationException(String rightName) {
        super("Zugriff verweigert: Das Recht '" + rightName
                + "' darf nur vergeben werden, wenn es selbst besessen wird.");
    }
}