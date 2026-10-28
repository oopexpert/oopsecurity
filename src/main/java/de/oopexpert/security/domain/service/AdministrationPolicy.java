package de.oopexpert.security.domain.service;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.LastAdminDeleteException;
import de.oopexpert.security.domain.model.exception.LastAdminRightRevokeException;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;

public final class AdministrationPolicy {

    private final SubjectHierarchyResolver subjectHierarchyResolver;
    private final RightHierarchyResolver rightHierarchyResolver;
    private final String adminRightName;

    public AdministrationPolicy(
            SubjectHierarchyResolver subjectHierarchyResolver,
            RightHierarchyResolver rightHierarchyResolver,
            String adminRightName) {
        this.subjectHierarchyResolver = Objects.requireNonNull(subjectHierarchyResolver);
        this.rightHierarchyResolver = Objects.requireNonNull(rightHierarchyResolver);
        this.adminRightName = Objects.requireNonNull(adminRightName);
    }

    public boolean isAdministrator(
            AbstractUser subject,
            SecuredObjectId target,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        return isAdministrator(subject, target, permissions, allGroups, null);
    }

    public void assertNotLastAdministrator(
            AbstractUser subject,
            SecuredObjectId target,
            Collection<User> allUsers,
            Collection<Group> allGroups,
            Collection<Permission> permissions) {
        if (!isAdministrator(subject, target, permissions, allGroups)) {
            return;
        }
        long administrators = allUsers.stream()
                .filter(user -> isAdministrator(user, target, permissions, allGroups))
                .count();
        if (administrators <= 1) {
            throw new LastAdminDeleteException();
        }
    }

    public void assertCanRevoke(
            Permission permission,
            Collection<User> allUsers,
            Collection<Group> allGroups,
            Collection<Permission> permissions) {
        if (!grantsAdminRight(permission.getAuthority())) {
            return;
        }
        boolean administratorRemains = allUsers.stream()
                .anyMatch(user -> isAdministrator(
                        user,
                        permission.getTarget(),
                        permissions,
                        allGroups,
                        permission.getId()));
        if (!administratorRemains) {
            throw new LastAdminRightRevokeException();
        }
    }

    /**
     * Prueft den Zustand nach einer Mutation: Es muss mindestens ein Administrator auf dem Ziel verbleiben.
     */
    public void assertAdministratorRemains(
            SecuredObjectId target,
            Collection<User> allUsers,
            Collection<Group> allGroups,
            Collection<Permission> permissions) {
        boolean administratorRemains = allUsers.stream()
                .anyMatch(user -> isAdministrator(user, target, permissions, allGroups));
        if (!administratorRemains) {
            throw new LastAdminRightRevokeException();
        }
    }

    private boolean isAdministrator(
            AbstractUser subject,
            SecuredObjectId target,
            Collection<Permission> permissions,
            Collection<Group> allGroups,
            PermissionId excludedPermission) {
        Set<AbstractUser> effectiveSubjects = subjectHierarchyResolver.effectiveSubjects(subject, allGroups);

        for (Permission permission : permissions) {
            if (excludedPermission != null && permission.getId().equals(excludedPermission)) {
                continue;
            }
            if (!permission.getTarget().equals(target)) {
                continue;
            }
            if (!effectiveSubjects.contains(permission.getSubject())) {
                continue;
            }
            if (grantsAdminRight(permission.getAuthority())) {
                return true;
            }
        }

        return false;
    }

    private boolean grantsAdminRight(AbstractRight authority) {
        return rightHierarchyResolver.effectiveRights(authority).stream()
                .anyMatch(right -> adminRightName.equals(right.getName()));
    }
}
