package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Optional;

/** Resolves stable security target ids to the consumer application's canonical business objects. */
public interface BusinessObjectResolverPort {

    /**
     * Resolve the live business object for its stable type/id. Return empty when it no longer exists
     * or is unavailable; never create a placeholder. This lookup does not register or unregister the
     * object as a security target.
     */
    Optional<SecuredObject> resolve(SecuredObjectId securedObjectId);
}
