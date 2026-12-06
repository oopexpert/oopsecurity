package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.AuthorityId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class InMemorySecurityDatabase {

    private final Map<Long, User> users = new ConcurrentHashMap<>();
    private final Map<Long, Group> groups = new ConcurrentHashMap<>();
    private final Map<Long, Right> rights = new ConcurrentHashMap<>();
    private final Map<Long, Role> roles = new ConcurrentHashMap<>();
    private final Map<Long, Permission> permissions = new ConcurrentHashMap<>();
    private final Map<String, java.util.Set<AuthorityId>> allowedAuthorities = new ConcurrentHashMap<>();
    private final Map<GrantableKey, java.util.Set<AuthorityId>> grantableAuthorities = new ConcurrentHashMap<>();

    private final AtomicLong userSequence = new AtomicLong();
    private final AtomicLong groupSequence = new AtomicLong();
    private final AtomicLong rightSequence = new AtomicLong();
    private final AtomicLong roleSequence = new AtomicLong();
    private final AtomicLong permissionSequence = new AtomicLong();

    synchronized Snapshot snapshot() {
        List<User> userSnapshot = new ArrayList<>(users.values());
        List<Group> groupSnapshot = new ArrayList<>(groups.values());
        List<Right> rightSnapshot = new ArrayList<>(rights.values());
        List<Role> roleSnapshot = new ArrayList<>(roles.values());
        List<Permission> permissionSnapshot = new ArrayList<>(permissions.values());
        Map<String, java.util.Set<AuthorityId>> allowedAuthoritySnapshot = new LinkedHashMap<>(allowedAuthorities);
        Map<GrantableKey, java.util.Set<AuthorityId>> grantableAuthoritySnapshot = new LinkedHashMap<>(grantableAuthorities);

        Map<User, UserState> userStates = new LinkedHashMap<>();
        userSnapshot.forEach(user -> userStates.put(
                user, new UserState(user.getName(), user.getPasswordHash(), user.isPasswordChangeRequired())));
        Map<Group, GroupState> groupStates = new LinkedHashMap<>();
        groupSnapshot.forEach(group -> groupStates.put(
                group, new GroupState(group.getName(), group.isDeleted(), List.copyOf(group.getMembers()))));
        Map<Right, RightState> rightStates = new LinkedHashMap<>();
        rightSnapshot.forEach(right -> rightStates.put(right, new RightState(right.getName(), right.isDeleted())));
        Map<Role, RoleState> roleStates = new LinkedHashMap<>();
        roleSnapshot.forEach(role -> roleStates.put(
                role,
                new RoleState(role.getName(), role.isDeleted(), List.copyOf(role.getContainedRights()))));

        return new Snapshot(
                userSnapshot,
                groupSnapshot,
                rightSnapshot,
                roleSnapshot,
                permissionSnapshot,
                userStates,
                groupStates,
                rightStates,
                roleStates,
                allowedAuthoritySnapshot,
                grantableAuthoritySnapshot,
                userSequence.get(),
                groupSequence.get(),
                rightSequence.get(),
                roleSequence.get(),
                permissionSequence.get());
    }

    synchronized void restore(Snapshot snapshot) {
        snapshot.userStates().forEach((user, state) ->
                user.restoreState(state.name(), state.passwordHash(), state.passwordChangeRequired()));
        snapshot.groupStates().forEach((group, state) ->
                group.restoreState(state.name(), state.deleted(), state.members()));
        snapshot.rightStates().forEach((right, state) -> right.restoreState(state.name(), state.deleted()));
        snapshot.roleStates().forEach((role, state) -> {
            role.restoreState(state.name(), state.deleted());
            role.restoreContainedRights(state.containedRights());
        });
        users.clear();
        snapshot.users().forEach(user -> users.put(user.getId(), user));
        groups.clear();
        snapshot.groups().forEach(group -> groups.put(group.getId(), group));
        rights.clear();
        snapshot.rights().forEach(right -> rights.put(right.getId(), right));
        roles.clear();
        snapshot.roles().forEach(role -> roles.put(role.getId(), role));
        permissions.clear();
        snapshot.permissions().forEach(permission -> permissions.put(permission.getId().value(), permission));
        allowedAuthorities.clear();
        allowedAuthorities.putAll(snapshot.allowedAuthorities());
        grantableAuthorities.clear();
        grantableAuthorities.putAll(snapshot.grantableAuthorities());
        userSequence.set(snapshot.userSequence());
        groupSequence.set(snapshot.groupSequence());
        rightSequence.set(snapshot.rightSequence());
        roleSequence.set(snapshot.roleSequence());
        permissionSequence.set(snapshot.permissionSequence());
    }

    record Snapshot(
            List<User> users,
            List<Group> groups,
            List<Right> rights,
            List<Role> roles,
            List<Permission> permissions,
            Map<User, UserState> userStates,
            Map<Group, GroupState> groupStates,
            Map<Right, RightState> rightStates,
            Map<Role, RoleState> roleStates,
            Map<String, java.util.Set<AuthorityId>> allowedAuthorities,
            Map<GrantableKey, java.util.Set<AuthorityId>> grantableAuthorities,
            long userSequence,
            long groupSequence,
            long rightSequence,
            long roleSequence,
            long permissionSequence) {
    }

    record UserState(String name, String passwordHash, boolean passwordChangeRequired) {
    }

    record GroupState(String name, boolean deleted, List<AbstractUser> members) {
    }

    record RightState(String name, boolean deleted) {
    }

    record RoleState(String name, boolean deleted, List<AbstractRight> containedRights) {
    }

    record GrantableKey(long roleId, String typeId) {
        GrantableKey {
            if (roleId <= 0) {
                throw new IllegalArgumentException("roleId must be positive");
            }
            java.util.Objects.requireNonNull(typeId, "typeId must not be null");
        }
    }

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

    Map<String, java.util.Set<AuthorityId>> allowedAuthorities() {
        return allowedAuthorities;
    }

    Map<GrantableKey, java.util.Set<AuthorityId>> grantableAuthorities() {
        return grantableAuthorities;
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
