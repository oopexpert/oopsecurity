package de.oopexpert.security.domain.service;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;

public final class AuthorizationPolicy {

    private final SubjectHierarchyResolver subjectHierarchyResolver;
    private final RightHierarchyResolver rightHierarchyResolver;

    public AuthorizationPolicy(
            SubjectHierarchyResolver subjectHierarchyResolver,
            RightHierarchyResolver rightHierarchyResolver) {
        this.subjectHierarchyResolver = Objects.requireNonNull(subjectHierarchyResolver);
        this.rightHierarchyResolver = Objects.requireNonNull(rightHierarchyResolver);
    }

    public boolean isPermitted(
            AbstractUser subject,
            AbstractRight requestedAuthority,
            SecuredObjectId target,
            Collection<Permission> permissions,
            Collection<Group> allGroups) {
        Objects.requireNonNull(subject, "subject must not be null");
        Objects.requireNonNull(requestedAuthority, "requestedAuthority must not be null");
        Objects.requireNonNull(target, "target must not be null");
        Objects.requireNonNull(permissions, "permissions must not be null");
        Objects.requireNonNull(allGroups, "allGroups must not be null");

        Set<AbstractUser> effectiveSubjects = subjectHierarchyResolver.effectiveSubjects(subject, allGroups);

        for (Permission permission : permissions) {
            if (!permission.getTarget().equals(target)) {
                continue;
            }
            if (!effectiveSubjects.contains(permission.getSubject())) {
                continue;
            }
            if (rightHierarchyResolver.effectiveRights(permission.getAuthority()).contains(requestedAuthority)) {
                return true;
            }
        }

        return false;
    }

    public Set<AbstractUser> effectiveSubjects(AbstractUser subject, Collection<Group> allGroups) {
        return subjectHierarchyResolver.effectiveSubjects(subject, allGroups);
    }

    public Set<AbstractRight> effectiveRights(AbstractRight authority) {
        return rightHierarchyResolver.effectiveRights(authority);
    }
}
