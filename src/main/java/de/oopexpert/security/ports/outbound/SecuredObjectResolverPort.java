package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Optional;

public interface SecuredObjectResolverPort {

    Optional<SecuredObject> resolve(SecuredObjectId securedObjectId);

    void register(SecuredObject securedObject);
}
