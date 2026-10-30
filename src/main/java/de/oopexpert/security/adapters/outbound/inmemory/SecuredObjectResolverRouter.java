package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;

import java.util.Objects;
import java.util.Optional;

/** Tracks target registration and delegates external object resolution to the consumer application. */
public final class SecuredObjectResolverRouter implements SecuredObjectResolverPort {

    private final SecuredObjectResolverPort registeredTargets;
    private final BusinessObjectResolverPort businessObjects;

    public SecuredObjectResolverRouter(
            SecuredObjectResolverPort registeredTargets,
            BusinessObjectResolverPort businessObjects) {
        this.registeredTargets = Objects.requireNonNull(registeredTargets, "registeredTargets must not be null");
        this.businessObjects = Objects.requireNonNull(businessObjects, "businessObjects must not be null");
    }

    @Override
    public Optional<SecuredObject> resolve(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        Optional<SecuredObject> registered = registeredTargets.resolve(securedObjectId);
        if (registered.isEmpty() || isSecurityOwned(securedObjectId)) {
            return registered;
        }
        return businessObjects.resolve(securedObjectId)
                .filter(object -> SecuredObjectId.of(object).equals(securedObjectId));
    }

    @Override
    public void register(SecuredObject securedObject) {
        Objects.requireNonNull(securedObject, "securedObject must not be null");
        SecuredObjectId securedObjectId = SecuredObjectId.of(securedObject);
        if (isSecurityOwned(securedObjectId)) {
            registeredTargets.register(securedObject);
            return;
        }
        SecuredObject canonical = businessObjects.resolve(securedObjectId)
                .filter(object -> SecuredObjectId.of(object).equals(securedObjectId))
                .orElseThrow(() -> new NotFoundException("BusinessObject", securedObjectId));
        registeredTargets.register(canonical);
    }

    @Override
    public void unregister(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        registeredTargets.unregister(securedObjectId);
    }

    private boolean isSecurityOwned(SecuredObjectId securedObjectId) {
        return securedObjectId.typeId().equals(SecuritySystem.class.getName())
                || securedObjectId.typeId().equals(Group.class.getName());
    }
}
