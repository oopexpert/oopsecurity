package de.oopexpert.security.domain.service;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class SubjectHierarchyResolver {

    public Set<AbstractUser> effectiveSubjects(AbstractUser subject, Collection<Group> allGroups) {
        Objects.requireNonNull(subject, "subject must not be null");
        Objects.requireNonNull(allGroups, "allGroups must not be null");

        Set<AbstractUser> result = new LinkedHashSet<>();
        result.add(subject);

        Deque<AbstractUser> queue = new ArrayDeque<>();
        queue.add(subject);

        while (!queue.isEmpty()) {
            AbstractUser current = queue.removeFirst();
            for (Group group : allGroups) {
                if (!group.isDeleted() && group.getMembers().contains(current) && result.add(group)) {
                    queue.addLast(group);
                }
            }
        }

        return Collections.unmodifiableSet(result);
    }

    public boolean wouldCreateCycle(Group parent, AbstractUser member) {
        Objects.requireNonNull(parent, "parent must not be null");
        Objects.requireNonNull(member, "member must not be null");
        if (parent.equals(member)) {
            return true;
        }
        return member instanceof Group group && group.containsTransitively(parent);
    }
}
