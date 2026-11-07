package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;

import java.util.Objects;
import java.util.Set;

public final class InMemoryAllowedAuthorities implements AllowedAuthoritiesPort {

    private final InMemorySecurityDatabase database;

    public InMemoryAllowedAuthorities(InMemorySecurityDatabase database) {
        this.database = Objects.requireNonNull(database, "database must not be null");
    }

    @Override
    public Set<AuthorityId> findAllowedAuthorities(String typeId) {
        Objects.requireNonNull(typeId, "typeId must not be null");
        return Set.copyOf(database.allowedAuthorities().getOrDefault(typeId, Set.of()));
    }

    @Override
    public void setAllowedAuthorities(String typeId, Set<AuthorityId> authorityIds) {
        Objects.requireNonNull(typeId, "typeId must not be null");
        Set<AuthorityId> exactAuthorities = Set.copyOf(authorityIds);
        database.allowedAuthorities().put(typeId, exactAuthorities);
    }
}
