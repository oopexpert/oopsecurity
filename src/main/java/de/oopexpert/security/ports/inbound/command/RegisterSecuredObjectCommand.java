package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.SecuredObject;

public record RegisterSecuredObjectCommand(SecuredObject securedObject) {
}
