package de.oopexpert.security.ports.outbound;

import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.UserId;

public interface IdGeneratorPort {

    UserId nextUserId();

    GroupId nextGroupId();

    RightId nextRightId();

    RoleId nextRoleId();

    PermissionId nextPermissionId();
}
