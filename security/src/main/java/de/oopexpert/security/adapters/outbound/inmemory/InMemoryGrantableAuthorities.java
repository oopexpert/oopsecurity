package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.ports.outbound.GrantableAuthoritiesPort;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class InMemoryGrantableAuthorities implements GrantableAuthoritiesPort {

    private final InMemorySecurityDatabase database;

    public InMemoryGrantableAuthorities(InMemorySecurityDatabase database) {
        this.database = Objects.requireNonNull(database, "database must not be null");
    }

    @Override
    public Map<RoleId, Set<AuthorityId>> findGrantableAuthorities(String typeId) {
        Objects.requireNonNull(typeId, "typeId must not be null");
        Map<RoleId, Set<AuthorityId>> configured = new LinkedHashMap<>();
        database.grantableAuthorities().forEach((key, authorities) -> {
            if (typeId.equals(key.typeId())) {
                configured.put(new RoleId(key.roleId()), authorities);
            }
        });
        return Map.copyOf(configured);
    }

    @Override
    public void setGrantableAuthorities(RoleId holderRoleId, String typeId, Set<AuthorityId> authorityIds) {
        Objects.requireNonNull(holderRoleId, "holderRoleId must not be null");
        Objects.requireNonNull(typeId, "typeId must not be null");
        Set<AuthorityId> exactAuthorities = Set.copyOf(authorityIds);
        database.grantableAuthorities().put(
                new InMemorySecurityDatabase.GrantableKey(holderRoleId.value(), typeId), exactAuthorities);
    }

    @Override
    public void clearGrantableAuthorities(RoleId holderRoleId, String typeId) {
        Objects.requireNonNull(holderRoleId, "holderRoleId must not be null");
        Objects.requireNonNull(typeId, "typeId must not be null");
        database.grantableAuthorities().remove(new InMemorySecurityDatabase.GrantableKey(holderRoleId.value(), typeId));
    }
}
