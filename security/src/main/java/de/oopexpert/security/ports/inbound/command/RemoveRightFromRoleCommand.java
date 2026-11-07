package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RoleId;

public record RemoveRightFromRoleCommand(RoleId roleId, AuthorityId authorityId) {
}
