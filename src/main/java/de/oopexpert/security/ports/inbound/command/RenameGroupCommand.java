package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.GroupId;

public record RenameGroupCommand(GroupId groupId, String name) {
}
