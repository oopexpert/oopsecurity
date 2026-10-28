package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemorySecuredObjectRegistry implements SecuredObjectResolverPort {

    private final Map<SecuredObjectId, SecuredObject> objects = new ConcurrentHashMap<>();

    @Override
    public Optional<SecuredObject> resolve(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        return Optional.ofNullable(objects.get(securedObjectId));
    }

    @Override
    public void register(SecuredObject securedObject) {
        Objects.requireNonNull(securedObject, "securedObject must not be null");
        objects.put(SecuredObjectId.of(securedObject), securedObject);
    }
}
