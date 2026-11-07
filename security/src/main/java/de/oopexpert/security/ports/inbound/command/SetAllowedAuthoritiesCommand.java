package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.AuthorityId;

import java.util.Set;

public record SetAllowedAuthoritiesCommand(String typeId, Set<AuthorityId> authorityIds) {

    public SetAllowedAuthoritiesCommand {
        if (authorityIds != null) {
            authorityIds = Set.copyOf(authorityIds);
        }
    }
}
