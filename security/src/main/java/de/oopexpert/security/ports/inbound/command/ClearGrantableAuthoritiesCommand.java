package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.RoleId;

public record ClearGrantableAuthoritiesCommand(RoleId holderRoleId, String typeId) {
}
