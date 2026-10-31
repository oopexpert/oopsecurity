package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.UserId;

public record RevokedUserCliSessionsView(UserId userId, int revokedCount) {
}
