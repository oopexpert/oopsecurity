package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.SecurityAction;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.DomainInvariantException;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecurityDomainException;
import de.oopexpert.security.domain.model.exception.UserAlreadyExistsException;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Handles user, group, and membership administration as one cohesive lifecycle. */
final class UserGroupHandler {

    private final UserRepositoryPort userRepository;
    private final PermissionRepositoryPort permissionRepository;
    private final SecuredObjectResolverPort securedObjectResolver;
    private final PasswordHasherPort passwordHasher;
    private final IdGeneratorPort idGenerator;
    private final SubjectHierarchyResolver subjectHierarchyResolver;
    private final AdministrationPolicy administrationPolicy;
    private final SecurityAccessPolicy accessPolicy;
    private final UserValidation userValidation;
    private final SecuredObjectId rootTarget;
    private final AccessGuard guard;

    UserGroupHandler(
            UserRepositoryPort userRepository,
            PermissionRepositoryPort permissionRepository,
            SecuredObjectResolverPort securedObjectResolver,
            PasswordHasherPort passwordHasher,
            IdGeneratorPort idGenerator,
            SubjectHierarchyResolver subjectHierarchyResolver,
            AdministrationPolicy administrationPolicy,
            SecurityAccessPolicy accessPolicy,
            UserValidation userValidation,
            SecuredObjectId rootTarget,
            AccessGuard guard) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.permissionRepository = Objects.requireNonNull(permissionRepository);
        this.securedObjectResolver = Objects.requireNonNull(securedObjectResolver);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.idGenerator = Objects.requireNonNull(idGenerator);
        this.subjectHierarchyResolver = Objects.requireNonNull(subjectHierarchyResolver);
        this.administrationPolicy = Objects.requireNonNull(administrationPolicy);
        this.accessPolicy = Objects.requireNonNull(accessPolicy);
        this.userValidation = Objects.requireNonNull(userValidation);
        this.rootTarget = Objects.requireNonNull(rootTarget);
        this.guard = Objects.requireNonNull(guard);
    }

    UserView createUser(CreateUserCommand command) {
        guard.require(SecurityAction.USER_CREATE, rootTarget);
        userValidation.validateUsername(command.username());
        userValidation.validatePassword(command.password());

        String username = command.username().trim();
        userRepository.findUserByUsername(username).ifPresent(existing -> {
            throw new UserAlreadyExistsException(username);
        });

        User user = new User(
                idGenerator.nextUserId().value(),
                username,
                passwordHasher.hash(command.password()));
        userRepository.save(user);
        return ViewMapper.toView(user);
    }

    UserView updateUser(UpdateUserCommand command) {
        guard.require(SecurityAction.USER_UPDATE, rootTarget);
        User user = requireUser(command.userId());
        userValidation.validateUsername(command.username());

        String username = command.username().trim();
        accessPolicy.assertUserRenamable(user, username);
        userRepository.findUserByUsername(username).ifPresent(existing -> {
            if (!existing.equals(user)) {
                throw new UserAlreadyExistsException(username);
            }
        });

        user.rename(username);
        if (command.newPassword() != null) {
            userValidation.validatePassword(command.newPassword());
            String hash = passwordHasher.hash(command.newPassword());
            if (user.equals(guard.principal())) {
                user.changePassword(hash);
            } else {
                user.setPasswordHash(hash);
                user.requirePasswordChange();
            }
        }
        userRepository.save(user);
        return ViewMapper.toView(user);
    }

    void deleteUser(UserId userId) {
        guard.require(SecurityAction.USER_DELETE, rootTarget);
        User user = requireUser(userId);
        accessPolicy.assertUserDeletable(user);
        List<User> allUsers = userRepository.findAllUsers();
        List<Group> allGroups = userRepository.findAllGroups();
        List<Permission> allPermissions = permissionRepository.findAll();

        Set<SecuredObjectId> administratorTargets = new LinkedHashSet<>();
        for (Permission permission : allPermissions) {
            if (administrationPolicy.isAdministrator(user, permission.getTarget(), allPermissions, allGroups)) {
                administratorTargets.add(permission.getTarget());
            }
        }
        for (SecuredObjectId target : administratorTargets) {
            administrationPolicy.assertNotLastAdministrator(user, target, allUsers, allGroups, allPermissions);
        }

        for (Group group : allGroups) {
            if (group.getMembers().contains(user)) {
                group.removeMember(user);
                userRepository.save(group);
            }
        }

        for (Permission permission : allPermissions) {
            if (permission.getSubject().equals(user)) {
                permissionRepository.delete(permission);
            }
        }

        userRepository.delete(user);
    }

    Optional<UserView> getUser(UserId userId) {
        User principal = guard.principal();
        if (!guard.isPermitted(SecurityAction.USER_READ, rootTarget) && !userId.equals(idOf(principal))) {
            return Optional.empty();
        }
        return userRepository.findUserById(userId).map(ViewMapper::toView);
    }

    List<UserView> getUsers() {
        User principal = guard.principal();
        List<UserView> result = new ArrayList<>();
        if (guard.isPermitted(SecurityAction.USER_READ, rootTarget)) {
            for (User user : userRepository.findAllUsers()) {
                result.add(ViewMapper.toView(user));
            }
        } else {
            userRepository.findUserById(idOf(principal)).ifPresent(user -> result.add(ViewMapper.toView(user)));
        }
        return result;
    }

    GroupView createGroup(CreateGroupCommand command) {
        guard.require(SecurityAction.GROUP_CREATE, rootTarget);
        userValidation.validateGroupName(command.name());

        String name = command.name().trim();
        userRepository.findGroupByName(name).ifPresent(existing -> {
            throw new DomainInvariantException("Eine Gruppe mit dem Namen '" + name + "' existiert schon.");
        });

        Group group = new Group(idGenerator.nextGroupId().value(), name);
        securedObjectResolver.register(group);
        try {
            userRepository.save(group);
        } catch (RuntimeException e) {
            securedObjectResolver.unregister(group.securedObjectId());
            throw e;
        }
        return ViewMapper.toView(group);
    }

    GroupView renameGroup(RenameGroupCommand command) {
        guard.require(SecurityAction.GROUP_UPDATE, rootTarget);
        Group group = requireGroup(command.groupId());
        userValidation.validateGroupName(command.name());
        String name = command.name().trim();
        userRepository.findGroupByName(name).ifPresent(existing -> {
            if (!existing.equals(group)) {
                throw new DomainInvariantException("Eine Gruppe mit dem Namen '" + name + "' existiert schon.");
            }
        });
        String previousName = group.getName();
        if (previousName.equals(name)) {
            return ViewMapper.toView(group);
        }
        group.rename(name);
        try {
            userRepository.save(group);
        } catch (RuntimeException e) {
            group.rename(previousName);
            throw e;
        }
        return ViewMapper.toView(group);
    }

    void deleteGroup(DeleteGroupCommand command) {
        guard.require(SecurityAction.GROUP_DELETE, rootTarget);
        Group group = requireGroup(command.groupId());
        List<Group> remainingGroups = userRepository.findAllGroups().stream()
                .filter(candidate -> !candidate.equals(group))
                .toList();
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                remainingGroups,
                permissionRepository.findAll());

        SecuredObjectId securedObjectId = group.securedObjectId();
        group.markDeleted();
        userRepository.save(group);

        List<Permission> targetPermissions = permissionRepository.findAll().stream()
                .filter(permission -> permission.getTarget().equals(securedObjectId))
                .toList();
        List<Permission> remainingPermissions = permissionRepository.findAll().stream()
                .filter(permission -> !permission.getTarget().equals(securedObjectId))
                .toList();
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                remainingGroups,
                remainingPermissions);
        securedObjectResolver.unregister(securedObjectId);
        for (Permission permission : targetPermissions) {
            permissionRepository.delete(permission);
        }
    }

    Optional<GroupView> getGroup(GroupId groupId) {
        guard.principal();
        Optional<Group> group = userRepository.findGroupById(groupId);
        if (group.isEmpty()) {
            return Optional.empty();
        }
        if (guard.isPermittedOrAdministrator(
                        SecurityAction.GROUP_READ, group.get().securedObjectId(), rootTarget)
                || subjectHierarchyResolver
                        .effectiveSubjects(guard.principal(), userRepository.findAllGroups())
                        .contains(group.get())) {
            return Optional.of(ViewMapper.toView(group.get()));
        }
        return Optional.empty();
    }

    List<GroupView> getGroups() {
        User principal = guard.principal();
        List<Group> allGroups = userRepository.findAllGroups();
        Set<AbstractUser> own = subjectHierarchyResolver.effectiveSubjects(principal, allGroups);
        List<GroupView> result = new ArrayList<>();
        for (Group group : allGroups) {
            if (own.contains(group)
                    || guard.isPermittedOrAdministrator(
                            SecurityAction.GROUP_READ, group.securedObjectId(), rootTarget)) {
                result.add(ViewMapper.toView(group));
            }
        }
        return result;
    }

    void addMember(AddMemberCommand command) {
        guard.authenticateFor(SecurityAction.GROUP_MEMBER_ADD, rootTarget);
        Group group = requireGroup(command.groupId());
        guard.requireOrAdministrator(SecurityAction.GROUP_MEMBER_ADD, group.securedObjectId(), rootTarget);
        AbstractUser member = requireSubject(command.memberId());

        accessPolicy.assertNoEscalationForMembership(
                guard.principal(),
                group,
                rootTarget,
                permissionRepository.findAll(),
                userRepository.findAllGroups());

        if (subjectHierarchyResolver.wouldCreateCycle(group, member)) {
            throw new DomainInvariantException("Die Mitgliedschaft würde einen Gruppenzyklus erzeugen.");
        }

        group.addMember(member);
        userRepository.save(group);
    }

    void removeMember(RemoveMemberCommand command) {
        guard.authenticateFor(SecurityAction.GROUP_MEMBER_REMOVE, rootTarget);
        Group group = requireGroup(command.groupId());
        guard.requireOrAdministrator(SecurityAction.GROUP_MEMBER_REMOVE, group.securedObjectId(), rootTarget);
        AbstractUser member = requireSubject(command.memberId());

        accessPolicy.assertNoEscalationForMembership(
                guard.principal(),
                group,
                rootTarget,
                permissionRepository.findAll(),
                userRepository.findAllGroups());

        boolean wasMember = group.getMembers().contains(member);
        group.removeMember(member);
        try {
            assertAdministratorRemains();
        } catch (SecurityDomainException e) {
            if (wasMember) {
                group.addMember(member);
            }
            throw e;
        }
        userRepository.save(group);
    }

    private void assertAdministratorRemains() {
        administrationPolicy.assertAdministratorRemains(
                rootTarget,
                userRepository.findAllUsers(),
                userRepository.findAllGroups(),
                permissionRepository.findAll());
    }

    private User requireUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return userRepository.findUserById(userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }

    private Group requireGroup(GroupId groupId) {
        Objects.requireNonNull(groupId, "groupId must not be null");
        return userRepository.findGroupById(groupId)
                .orElseThrow(() -> new NotFoundException("Group", groupId));
    }

    private AbstractUser requireSubject(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        return userRepository.findById(subjectId)
                .orElseThrow(() -> new NotFoundException("Subject", subjectId));
    }

    private static UserId idOf(User user) {
        return new UserId(user.getId());
    }
}
