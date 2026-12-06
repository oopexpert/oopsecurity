package de.oopexpert.security.domain.model.exception;

public final class PrivilegeEscalationException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public PrivilegeEscalationException(String rightName) {
        super("Zugriff verweigert: Das Recht '" + rightName
                + "' darf nur vergeben werden, wenn es selbst besessen wird.");
    }

    public static PrivilegeEscalationException exceedsGrantCeiling(String authorityName) {
        return new PrivilegeEscalationException(new GrantCeilingFailure(authorityName));
    }

    private PrivilegeEscalationException(GrantCeilingFailure failure) {
        super(failure.message());
    }

    private record GrantCeilingFailure(String authorityName) {

        private String message() {
            return "Die Autoritaet '" + authorityName + "' liegt ausserhalb der konfigurierten Vergabegrenze.";
        }
    }
}
