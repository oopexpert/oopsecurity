package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.UserView;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Wandelt Domain-Entitaeten in unveraenderliche Views um, damit weder Passwort-Hashes
 * noch veraenderliche Domain-Objekte die Anwendungsgrenze verlassen.
 */
final class ViewMapper {

    private ViewMapper() {
    }

    static UserView toView(User user) {
        return new UserView(new UserId(user.getId()), user.getName(), user.isPasswordChangeRequired());
    }

    static GroupView toView(Group group) {
        Set<SubjectId> members = new LinkedHashSet<>();
        for (AbstractUser member : group.getMembers()) {
            if (!(member instanceof Group memberGroup) || !memberGroup.isDeleted()) {
                members.add(member.getSubjectId());
            }
        }
        return new GroupView(new GroupId(group.getId()), group.getName(), members);
    }

    static RightView toView(Right right) {
        return new RightView(new RightId(right.getId()), right.getName());
    }

    static RoleView toView(Role role) {
        Set<AuthorityId> contained = new LinkedHashSet<>();
        for (AbstractRight right : role.getContainedRights()) {
            contained.add(right.getAuthorityId());
        }
        return new RoleView(new RoleId(role.getId()), role.getName(), contained);
    }

    static PermissionView toView(Permission permission) {
        return new PermissionView(
                permission.getId(),
                permission.getSubject().getSubjectId(),
                permission.getAuthority().getAuthorityId(),
                permission.getTarget());
    }
}
