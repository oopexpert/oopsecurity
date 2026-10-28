package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;

import java.util.Objects;

public record PermissionView(
        PermissionId id,
        SubjectId subjectId,
        AuthorityId authorityId,
        SecuredObjectId target) {

    public PermissionView {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        Objects.requireNonNull(authorityId, "authorityId must not be null");
        Objects.requireNonNull(target, "target must not be null");
    }
}