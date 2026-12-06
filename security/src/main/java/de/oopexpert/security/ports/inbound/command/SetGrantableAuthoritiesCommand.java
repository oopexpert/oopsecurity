package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;

import java.util.Set;

public record SetGrantableAuthoritiesCommand(RoleId holderRoleId, String typeId, Set<AuthorityId> authorityIds) {

    public SetGrantableAuthoritiesCommand {
        if (authorityIds != null) {
            authorityIds = Set.copyOf(authorityIds);
        }
    }
}
