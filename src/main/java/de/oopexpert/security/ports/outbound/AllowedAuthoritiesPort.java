package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.ids.AuthorityId;

import java.util.Set;

/** Persists the exact authorities that may be assigned to each secured-object type. */
public interface AllowedAuthoritiesPort {

    /** Returns an empty immutable set for types that have not been configured. */
    Set<AuthorityId> findAllowedAuthorities(String typeId);

    /** Replaces, rather than augments, the exact allowed set for {@code typeId}. */
    void setAllowedAuthorities(String typeId, Set<AuthorityId> authorityIds);
}
