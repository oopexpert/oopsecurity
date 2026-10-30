package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Optional;

public interface SecuredObjectResolverPort {

    /**
     * Resolves the canonical business-object instance for its stable type/id. Return empty when the
     * business object no longer exists or is not available; never manufacture a placeholder object.
     */
    Optional<SecuredObject> resolve(SecuredObjectId securedObjectId);

    /**
     * Registers the object as a security target, not as a business entity. Must be atomic and reject an
     * already registered id. The consumer owns persistence of the business object itself.
     */
    void register(SecuredObject securedObject);

    /**
     * Removes the object's security-target registration only; must not delete the business entity.
     * Must be atomic. Unknown ids may be ignored.
     */
    void unregister(SecuredObjectId securedObjectId);
}
