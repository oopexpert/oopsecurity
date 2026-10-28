package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;

import java.util.Objects;

public record UserView(UserId id, String name, boolean passwordChangeRequired) {

    public UserView {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
    }

    public SubjectId subjectId() {
        return SubjectId.of(id);
    }
}