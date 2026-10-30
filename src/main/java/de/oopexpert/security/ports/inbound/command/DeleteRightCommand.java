package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.RightId;

public record DeleteRightCommand(RightId rightId) {
}
