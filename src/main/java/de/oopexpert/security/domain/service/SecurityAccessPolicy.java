package de.oopexpert.security.domain.service;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecurityRights;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.PrivilegeEscalationException;
import de.oopexpert.security.domain.model.exception.SystemObjectProtectedException;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Zugriffs- und Schutzregeln der Sicherheitsverwaltung. Die Verwaltung nutzt damit dasselbe
 * Rechtemodell (Subjekt, Recht, geschuetztes Objekt) wie jeder Konsument der Bibliothek.
 */
public final class SecurityAccessPolicy {

    private final AuthorizationPolicy authorizationPolicy;
    private final AdministrationPolicy administrationPolicy;

    public SecurityAccessPolicy(
            AuthorizationPolicy authorizationPolicy,
            AdministrationPolicy administrationPolicy) {
        this.authorizationPolicy = Objects.requireNonNull(authorizationPolicy);
        this.administrationPolicy = Objects.requireNonNull(administrationPolicy);
    }

    public boolean isPermitted(
            AbstractUser principal,
            SecurityAction action,
            SecuredObjectId target,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        Objects.requireNonNull(principal, "principal must not be null");
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(target, "target must not be null");

        Set<AbstractUser> effectiveSubjects = authorizationPolicy.effectiveSubjects(principal, allGroups);
        String rightName = action.rightName();
        for (Permission permission : permissions) {
            if (!permission.getTarget().equals(target)
                    || !effectiveSubjects.contains(permission.getSubject())) {
                continue;
            }
            for (AbstractRight right : authorizationPolicy.effectiveRights(permission.getAuthority())) {
                if (rightName.equals(right.getName())) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isAdministrator(
            AbstractUser principal,
            SecuredObjectId rootTarget,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        return administrationPolicy.isAdministrator(principal, rootTarget, permissions, allGroups);
    }

    /**
     * Wer kein Administrator ist, darf nur Rechte vergeben, die er auf dem Ziel selbst besitzt.
     */
    public void assertNoEscalation(
            AbstractUser principal,
            AbstractRight authority,
            SecuredObjectId target,
            SecuredObjectId rootTarget,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        if (isAdministrator(principal, rootTarget, permissions, allGroups)) {
            return;
        }
        for (AbstractRight right : authorizationPolicy.effectiveRights(authority)) {
            if (right instanceof Role) {
                continue;
            }
            if (!authorizationPolicy.isPermitted(principal, right, target, permissions, allGroups)) {
                throw new PrivilegeEscalationException(right.getName());
            }
        }
    }

    /**
     * Ein neues Mitglied erbt alle Berechtigungen der Gruppe (und ihrer Obergruppen).
     */
    public void assertNoEscalationForMembership(
            AbstractUser principal,
            Group group,
            SecuredObjectId rootTarget,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        if (isAdministrator(principal, rootTarget, permissions, allGroups)) {
            return;
        }
        Set<AbstractUser> inherited = authorizationPolicy.effectiveSubjects(group, allGroups);
        for (Permission permission : permissions) {
            if (inherited.contains(permission.getSubject())) {
                assertNoEscalation(
                        principal,
                        permission.getAuthority(),
                        permission.getTarget(),
                        rootTarget,
                        permissions,
                        allGroups);
            }
        }
    }

    /**
     * Ein Recht, das einer vergebenen Rolle hinzugefuegt wird, wirkt auf allen Zielen, auf denen die Rolle gilt.
     */
    public void assertNoEscalationForRoleChange(
            AbstractUser principal,
            Role role,
            AbstractRight addedAuthority,
            SecuredObjectId rootTarget,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        if (isAdministrator(principal, rootTarget, permissions, allGroups)) {
            return;
        }
        Set<SecuredObjectId> targets = new LinkedHashSet<>();
        for (Permission permission : permissions) {
            if (authorizationPolicy.effectiveRights(permission.getAuthority()).contains(role)) {
                targets.add(permission.getTarget());
            }
        }
        for (SecuredObjectId target : targets) {
            assertNoEscalation(principal, addedAuthority, target, rootTarget, permissions, allGroups);
        }
    }

    public void assertRoleModifiable(Role role) {
        Objects.requireNonNull(role, "role must not be null");
        if (SecurityRights.isSystemRole(role.getName())) {
            throw new SystemObjectProtectedException(role.getName());
        }
    }

    public void assertRoleRenamable(Role role, String newName) {
        Objects.requireNonNull(role, "role must not be null");
        Objects.requireNonNull(newName, "newName must not be null");
        if (SecurityRights.isSystemRole(role.getName()) && !role.getName().equals(newName)) {
            throw new SystemObjectProtectedException(role.getName());
        }
    }

    public void assertRoleDeletable(Role role) {
        assertRoleModifiable(role);
    }

    public void assertRightModifiable(Right right) {
        Objects.requireNonNull(right, "right must not be null");
        if (SecurityRights.isSystemRight(right.getName())) {
            throw new SystemObjectProtectedException(right.getName());
        }
    }

    public void assertUserDeletable(User user) {
        Objects.requireNonNull(user, "user must not be null");
        if (SecurityDefaults.ADMIN_USERNAME.equals(user.getName())) {
            throw new SystemObjectProtectedException(user.getName());
        }
    }

    public void assertUserRenamable(User user, String newName) {
        Objects.requireNonNull(user, "user must not be null");
        if (SecurityDefaults.ADMIN_USERNAME.equals(user.getName()) && !user.getName().equals(newName)) {
            throw new SystemObjectProtectedException(user.getName());
        }
    }
}
