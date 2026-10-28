package de.oopexpert.security.ports.inbound.view;

import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public record GroupView(GroupId id, String name, Set<SubjectId> members) {

    public GroupView {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        members = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(members)));
    }

    public SubjectId subjectId() {
        return SubjectId.of(id);
    }
}