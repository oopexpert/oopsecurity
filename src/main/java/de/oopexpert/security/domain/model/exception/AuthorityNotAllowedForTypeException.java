package de.oopexpert.security.domain.model.exception;

import de.oopexpert.security.domain.model.ids.AuthorityId;

public final class AuthorityNotAllowedForTypeException extends SecurityDomainException {

    private static final long serialVersionUID = 1L;

    public AuthorityNotAllowedForTypeException(AuthorityId authorityId, String typeId) {
        super("Die Berechtigung " + authorityId + " ist fuer den Objekttyp " + typeId + " nicht freigegeben.");
    }
}
