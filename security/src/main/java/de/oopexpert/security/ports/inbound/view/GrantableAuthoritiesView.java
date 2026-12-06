package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.List;
import java.util.Objects;

public record GrantableAuthoritiesView(
        RoleId holderRoleId,
        String holderRoleName,
        String typeId,
        List<AllowedAuthorityView> authorities) {

    public GrantableAuthoritiesView {
        Objects.requireNonNull(holderRoleId, "holderRoleId must not be null");
        Objects.requireNonNull(holderRoleName, "holderRoleName must not be null");
        Objects.requireNonNull(typeId, "typeId must not be null");
        authorities = List.copyOf(Objects.requireNonNull(authorities, "authorities must not be null"));
    }
}
