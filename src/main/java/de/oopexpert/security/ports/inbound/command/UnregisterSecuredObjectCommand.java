package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.SecuredObjectId;

public record UnregisterSecuredObjectCommand(SecuredObjectId securedObjectId) {
}
