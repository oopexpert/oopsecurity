package de.oopexpert.security.webadmin;

import de.oopexpert.security.domain.model.SecuredObject;

public record DemoObject(long id, String typeId) implements SecuredObject {
    @Override public long getId() { return id; }
    @Override public String getTypeId() { return typeId; }
}
