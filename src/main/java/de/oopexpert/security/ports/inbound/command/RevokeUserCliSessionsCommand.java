package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.UserId;

public record RevokeUserCliSessionsCommand(UserId userId) {
}
