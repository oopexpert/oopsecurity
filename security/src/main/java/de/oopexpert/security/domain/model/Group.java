package de.oopexpert.security.domain.model;

import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class Group extends AbstractUser implements SecuredObject {

    private final Set<AbstractUser> members = new LinkedHashSet<>();
    private boolean deleted;

    public Group(long id, String name) {
        super(id, name);
    }

    public Set<AbstractUser> getMembers() {
        return Collections.unmodifiableSet(members);
    }

    public boolean isDeleted() {
        return deleted;
    }

    @Override
    public String getTypeId() {
        return Group.class.getName();
    }

    public SecuredObjectId securedObjectId() {
        return SecuredObjectId.of(this);
    }

    public void markDeleted() {
        deleted = true;
    }

    public void restoreActive() {
        deleted = false;
    }

    public void restoreState(String name, boolean deleted, Collection<AbstractUser> restoredMembers) {
        rename(name);
        members.clear();
        members.addAll(restoredMembers);
        this.deleted = deleted;
    }

    public void addMember(AbstractUser member) {
        Objects.requireNonNull(member, "member must not be null");
        if (member.equals(this)) {
            throw new DomainInvariantException("Eine Gruppe kann sich nicht selbst als Mitglied enthalten.");
        }
        if (member instanceof Group group && group.containsTransitively(this)) {
            throw new DomainInvariantException("Die Mitgliedschaft würde einen Gruppenzyklus erzeugen.");
        }
        members.add(member);
    }

    public void removeMember(AbstractUser member) {
        members.remove(member);
    }

    public boolean containsTransitively(AbstractUser candidate) {
        return containsTransitively(candidate, new LinkedHashSet<>());
    }

    private boolean containsTransitively(AbstractUser candidate, Set<String> visited) {
        for (AbstractUser member : members) {
            if (member.equals(candidate)) {
                return true;
            }
            if (member instanceof Group group) {
                String key = group.getClass().getName() + ':' + group.getId();
                if (visited.add(key) && group.containsTransitively(candidate, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public SubjectId getSubjectId() {
        return SubjectId.of(new GroupId(getId()));
    }

    @Override
    public String toString() {
        return "Group{id=" + getId() + ", name='" + getName() + "'}";
    }
}
