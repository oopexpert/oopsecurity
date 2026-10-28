package de.oopexpert.security.ports.inbound.command;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;

public record GrantPermissionCommand(
        SubjectId subjectId,
        AuthorityId authorityId,
        SecuredObjectId target) {
}
