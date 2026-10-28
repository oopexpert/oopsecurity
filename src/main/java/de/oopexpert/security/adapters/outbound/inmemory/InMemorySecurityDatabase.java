package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class InMemorySecurityDatabase {

    private final Map<Long, User> users = new ConcurrentHashMap<>();
    private final Map<Long, Group> groups = new ConcurrentHashMap<>();
    private final Map<Long, Right> rights = new ConcurrentHashMap<>();
    private final Map<Long, Role> roles = new ConcurrentHashMap<>();
    private final Map<Long, Permission> permissions = new ConcurrentHashMap<>();

    private final AtomicLong userSequence = new AtomicLong();
    private final AtomicLong groupSequence = new AtomicLong();
    private final AtomicLong rightSequence = new AtomicLong();
    private final AtomicLong roleSequence = new AtomicLong();
    private final AtomicLong permissionSequence = new AtomicLong();

    Map<Long, User> users() {
        return users;
    }

    Map<Long, Group> groups() {
        return groups;
    }

    Map<Long, Right> rights() {
        return rights;
    }

    Map<Long, Role> roles() {
        return roles;
    }

    Map<Long, Permission> permissions() {
        return permissions;
    }

    long nextUserId() {
        return userSequence.incrementAndGet();
    }

    long nextGroupId() {
        return groupSequence.incrementAndGet();
    }

    long nextRightId() {
        return rightSequence.incrementAndGet();
    }

    long nextRoleId() {
        return roleSequence.incrementAndGet();
    }

    long nextPermissionId() {
        return permissionSequence.incrementAndGet();
    }
}
