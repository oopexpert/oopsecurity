package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;

import java.util.Objects;

public final class InMemoryIdGenerator implements IdGeneratorPort {

    private final InMemorySecurityDatabase database;

    public InMemoryIdGenerator(InMemorySecurityDatabase database) {
        this.database = Objects.requireNonNull(database);
    }

    @Override
    public UserId nextUserId() {
        return new UserId(database.nextUserId());
    }

    @Override
    public GroupId nextGroupId() {
        return new GroupId(database.nextGroupId());
    }

    @Override
    public RightId nextRightId() {
        return new RightId(database.nextRightId());
    }

    @Override
    public RoleId nextRoleId() {
        return new RoleId(database.nextRoleId());
    }

    @Override
    public PermissionId nextPermissionId() {
        return new PermissionId(database.nextPermissionId());
    }
}
