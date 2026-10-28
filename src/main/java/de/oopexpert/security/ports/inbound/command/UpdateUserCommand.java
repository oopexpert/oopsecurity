package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.UserId;

public record UpdateUserCommand(UserId userId, String username, String newPassword) {
}
