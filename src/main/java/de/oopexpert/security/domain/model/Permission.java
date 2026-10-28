package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;

import java.util.Objects;

public final class Permission {

    private final PermissionId id;
    private final AbstractUser subject;
    private final AbstractRight authority;
    private final SecuredObjectId target;

    public Permission(PermissionId id, AbstractUser subject, AbstractRight authority, SecuredObjectId target) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.subject = Objects.requireNonNull(subject, "subject must not be null");
        this.authority = Objects.requireNonNull(authority, "authority must not be null");
        this.target = Objects.requireNonNull(target, "target must not be null");
    }

    public PermissionId getId() {
        return id;
    }

    public AbstractUser getSubject() {
        return subject;
    }

    public AbstractRight getAuthority() {
        return authority;
    }

    public SecuredObjectId getTarget() {
        return target;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Permission that)) {
            return false;
        }
        return subject.equals(that.subject)
                && authority.equals(that.authority)
                && target.equals(that.target);
    }

    @Override
    public int hashCode() {
        return Objects.hash(subject, authority, target);
    }

    @Override
    public String toString() {
        return "Permission{id=" + id.value()
                + ", subject=" + subject
                + ", authority=" + authority
                + ", target=" + target
                + '}';
    }
}
