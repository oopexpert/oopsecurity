package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.Map;
import java.util.Set;

/** Persists exact authority ceilings for holder roles and secured-object types. */
public interface GrantableAuthoritiesPort {

    /** Returns configured holder roles; a present role with an empty set is an explicit denial. */
    Map<RoleId, Set<AuthorityId>> findGrantableAuthorities(String typeId);

    /** Replaces the exact grantable authority set for the holder role and type. */
    void setGrantableAuthorities(RoleId holderRoleId, String typeId, Set<AuthorityId> authorityIds);

    /** Removes the configuration, restoring the unconfigured behavior. */
    void clearGrantableAuthorities(RoleId holderRoleId, String typeId);
}
