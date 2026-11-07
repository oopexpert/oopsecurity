package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.AuthorityId;

public record AllowedAuthorityView(AuthorityId authorityId, String name) {
}
