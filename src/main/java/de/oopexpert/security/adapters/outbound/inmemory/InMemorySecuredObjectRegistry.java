package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemorySecuredObjectRegistry implements SecuredObjectResolverPort {

    private final Map<SecuredObjectId, SecuredObject> objects = new ConcurrentHashMap<>();

    synchronized Map<SecuredObjectId, SecuredObject> snapshot() {
        return new LinkedHashMap<>(objects);
    }

    synchronized void restore(Map<SecuredObjectId, SecuredObject> snapshot) {
        objects.clear();
        objects.putAll(snapshot);
    }

    @Override
    public Optional<SecuredObject> resolve(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        return Optional.ofNullable(objects.get(securedObjectId));
    }

    @Override
    public void register(SecuredObject securedObject) {
        Objects.requireNonNull(securedObject, "securedObject must not be null");
        SecuredObjectId securedObjectId = SecuredObjectId.of(securedObject);
        SecuredObject existing = objects.putIfAbsent(securedObjectId, securedObject);
        if (existing != null) {
            throw new SecuredObjectAlreadyRegisteredException(securedObjectId);
        }
    }

    @Override
    public void unregister(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        objects.remove(securedObjectId);
    }
}
