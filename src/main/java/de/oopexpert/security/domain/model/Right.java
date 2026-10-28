package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.RightId;

public final class Right extends AbstractRight {

    public Right(long id, String name) {
        super(id, name);
    }

    @Override
    public AuthorityId getAuthorityId() {
        return AuthorityId.of(new RightId(getId()));
    }

    @Override
    public String toString() {
        return "Right{id=" + getId() + ", name='" + getName() + "'}";
    }
}
