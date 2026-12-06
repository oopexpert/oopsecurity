package de.oopexpert.security.application;

import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.domain.service.AdministrationPolicy;
import de.oopexpert.security.domain.service.AuthorizationPolicy;
import de.oopexpert.security.domain.service.SecurityAccessPolicy;
import de.oopexpert.security.domain.service.SubjectHierarchyResolver;
import de.oopexpert.security.domain.service.UserValidation;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.LoginSessionView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.SecuredObjectView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.inbound.view.RevokedUserCliSessionsView;
import de.oopexpert.security.ports.inbound.view.AllowedAuthorityView;
import de.oopexpert.security.ports.inbound.view.GrantableAuthoritiesView;
import de.oopexpert.security.ports.outbound.AuditPort;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.GrantableAuthoritiesPort;
import de.oopexpert.security.ports.outbound.ClockPort;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.LoginAttemptTrackerPort;
import de.oopexpert.security.ports.outbound.PasswordHasherPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/** Public use-case facade and the single shared read/write transaction boundary. */
public final class SecurityApplicationService implements SecurityUseCase {

    private final ServiceExecutionBoundary executionBoundary;
    private final RightAndRoleHandler rightAndRoleHandler;
    private final UserGroupHandler userGroupHandler;
    private final PermissionAndSecuredObjectHandler permissionHandler;
    private final AuthenticationAndSessionHandler authenticationHandler;

    public SecurityApplicationService(
            UserRepositoryPort userRepository,
            RightRepositoryPort rightRepository,
            PermissionRepositoryPort permissionRepository,
            AllowedAuthoritiesPort allowedAuthorities,
            GrantableAuthoritiesPort grantableAuthorities,
            SecuredObjectResolverPort securedObjectResolver,
            PasswordHasherPort passwordHasher,
            IdGeneratorPort idGenerator,
            SessionPort session,
            SubjectHierarchyResolver subjectHierarchyResolver,
            AuthorizationPolicy authorizationPolicy,
            AdministrationPolicy administrationPolicy,
            UserValidation userValidation,
            SecuredObjectId rootTarget,
            AccessGuard guard,
            SecurityAccessPolicy accessPolicy,
            AuditPort audit,
            ClockPort clock,
            UnitOfWorkPort unitOfWork,
            LoginAttemptTrackerPort loginAttempts,
            int loginFailureThreshold,
            Duration loginFailureWindow,
            Duration loginLockoutDuration,
            SessionTokenPort sessionTokens) {
        Objects.requireNonNull(rootTarget);
        Objects.requireNonNull(guard);
        this.executionBoundary = new ServiceExecutionBoundary(unitOfWork);
        this.rightAndRoleHandler = new RightAndRoleHandler(
                userRepository,
                rightRepository,
                permissionRepository,
                idGenerator,
                authorizationPolicy,
                administrationPolicy,
                accessPolicy,
                userValidation,
                rootTarget,
                guard);
        this.userGroupHandler = new UserGroupHandler(
                userRepository,
                permissionRepository,
                securedObjectResolver,
                passwordHasher,
                idGenerator,
                subjectHierarchyResolver,
                administrationPolicy,
                accessPolicy,
                userValidation,
                rootTarget,
                guard);
        this.permissionHandler = new PermissionAndSecuredObjectHandler(
                userRepository,
                rightRepository,
                permissionRepository,
                allowedAuthorities,
                grantableAuthorities,
                securedObjectResolver,
                idGenerator,
                subjectHierarchyResolver,
                authorizationPolicy,
                administrationPolicy,
                accessPolicy,
                rootTarget,
                guard,
                audit,
                clock);
        this.authenticationHandler = new AuthenticationAndSessionHandler(
                userRepository,
                passwordHasher,
                session,
                guard,
                audit,
                clock,
                loginAttempts,
                userValidation,
                sessionTokens,
                rootTarget,
                executionBoundary,
                loginFailureThreshold,
                loginFailureWindow,
                loginLockoutDuration);
    }

    @Override
    public UserView createUser(CreateUserCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return userGroupHandler.createUser(command);
        });
    }

    @Override
    public UserView updateUser(UpdateUserCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return userGroupHandler.updateUser(command);
        });
    }

    @Override
    public void deleteUser(UserId userId) {
        writeAction(() -> userGroupHandler.deleteUser(userId));
    }

    @Override
    public RevokedUserCliSessionsView revokeUserCliSessions(RevokeUserCliSessionsCommand command) {
        return write(() -> authenticationHandler.revokeUserCliSessions(command));
    }

    @Override
    public Optional<UserView> getUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return read(() -> userGroupHandler.getUser(userId));
    }

    @Override
    public List<UserView> getUsers() {
        return read(userGroupHandler::getUsers);
    }

    @Override
    public GroupView createGroup(CreateGroupCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return userGroupHandler.createGroup(command);
        });
    }

    @Override
    public GroupView renameGroup(RenameGroupCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return userGroupHandler.renameGroup(command);
        });
    }

    @Override
    public void deleteGroup(DeleteGroupCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> userGroupHandler.deleteGroup(command));
    }

    @Override
    public Optional<GroupView> getGroup(GroupId groupId) {
        Objects.requireNonNull(groupId, "groupId must not be null");
        return read(() -> userGroupHandler.getGroup(groupId));
    }

    @Override
    public List<GroupView> getGroups() {
        return read(userGroupHandler::getGroups);
    }

    @Override
    public void addMember(AddMemberCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> userGroupHandler.addMember(command));
    }

    @Override
    public void removeMember(RemoveMemberCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> userGroupHandler.removeMember(command));
    }

    @Override
    public RightView createRight(CreateRightCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return rightAndRoleHandler.createRight(command);
        });
    }

    @Override
    public RightView renameRight(RenameRightCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return rightAndRoleHandler.renameRight(command);
        });
    }

    @Override
    public void deleteRight(DeleteRightCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> rightAndRoleHandler.deleteRight(command));
    }

    @Override
    public Optional<RightView> getRight(RightId rightId) {
        Objects.requireNonNull(rightId, "rightId must not be null");
        return read(() -> rightAndRoleHandler.getRight(rightId));
    }

    @Override
    public List<RightView> getRights() {
        return read(rightAndRoleHandler::getRights);
    }

    @Override
    public RoleView createRole(CreateRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return rightAndRoleHandler.createRole(command);
        });
    }

    @Override
    public RoleView renameRole(RenameRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return rightAndRoleHandler.renameRole(command);
        });
    }

    @Override
    public void deleteRole(DeleteRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> rightAndRoleHandler.deleteRole(command));
    }

    @Override
    public Optional<RoleView> getRole(RoleId roleId) {
        Objects.requireNonNull(roleId, "roleId must not be null");
        return read(() -> rightAndRoleHandler.getRole(roleId));
    }

    @Override
    public List<RoleView> getRoles() {
        return read(rightAndRoleHandler::getRoles);
    }

    @Override
    public Map<String, RoleView> getRolesAsMap() {
        return read(rightAndRoleHandler::getRolesAsMap);
    }

    @Override
    public void addRightToRole(AddRightToRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> rightAndRoleHandler.addRightToRole(command));
    }

    @Override
    public void removeRightFromRole(RemoveRightFromRoleCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> rightAndRoleHandler.removeRightFromRole(command));
    }

    @Override
    public void registerSecuredObject(RegisterSecuredObjectCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> permissionHandler.registerSecuredObject(command));
    }

    @Override
    public void unregisterSecuredObject(UnregisterSecuredObjectCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> permissionHandler.unregisterSecuredObject(command));
    }

    @Override
    public PermissionView grantPermission(GrantPermissionCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return write(() -> {
            Objects.requireNonNull(command, "command must not be null");
            return permissionHandler.grantPermission(command);
        });
    }

    @Override
    public void revokePermission(PermissionId permissionId) {
        writeAction(() -> permissionHandler.revokePermission(permissionId));
    }

    @Override
    public Optional<PermissionView> getPermission(
            SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target) {
        return read(() -> permissionHandler.getPermission(subjectId, authorityId, target));
    }

    @Override
    public List<PermissionView> getPermissions(SubjectId subjectId) {
        return read(() -> permissionHandler.getPermissions(subjectId));
    }

    @Override
    public List<PermissionView> getEffectivePermissions(SubjectId subjectId) {
        return read(() -> permissionHandler.getEffectivePermissions(subjectId));
    }

    @Override
    public boolean hasPermission(SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target) {
        return read(() -> permissionHandler.hasPermission(subjectId, authorityId, target));
    }

    @Override
    public List<SecuredObjectView> getPermittedSecuredObjects(
            SubjectId subjectId,
            AuthorityId authorityId,
            Class<? extends SecuredObject> securedObjectType) {
        Objects.requireNonNull(securedObjectType, "securedObjectType must not be null");
        return read(() -> permissionHandler.getPermittedSecuredObjects(subjectId, authorityId, securedObjectType));
    }

    @Override
    public List<UserView> getUsersWithAuthority(AuthorityId authorityId, SecuredObjectId target) {
        return read(() -> permissionHandler.getUsersWithAuthority(authorityId, target));
    }

    @Override
    public List<AllowedAuthorityView> getAllowedAuthorities(String typeId) {
        return read(() -> permissionHandler.getAllowedAuthorities(typeId));
    }

    @Override
    public void setAllowedAuthorities(SetAllowedAuthoritiesCommand command) {
        writeAction(() -> permissionHandler.setAllowedAuthorities(command));
    }

    @Override
    public List<GrantableAuthoritiesView> getGrantableAuthorities(String typeId) {
        return read(() -> permissionHandler.getGrantableAuthorities(typeId));
    }

    @Override
    public void setGrantableAuthorities(SetGrantableAuthoritiesCommand command) {
        writeAction(() -> permissionHandler.setGrantableAuthorities(command));
    }

    @Override
    public void clearGrantableAuthorities(ClearGrantableAuthoritiesCommand command) {
        writeAction(() -> permissionHandler.clearGrantableAuthorities(command));
    }

    @Override
    public LoginSessionView login(LoginCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        return authenticationHandler.login(command);
    }

    @Override
    public Optional<LoginSessionView> currentLogin() {
        return authenticationHandler.currentLogin();
    }

    @Override
    public void changeOwnPassword(ChangeOwnPasswordCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        writeAction(() -> authenticationHandler.changeOwnPassword(command));
    }

    @Override
    public void logout() {
        authenticationHandler.logout();
    }

    private <T> T read(Supplier<T> action) {
        return executionBoundary.read(action);
    }

    private <T> T write(Supplier<T> action) {
        return executionBoundary.write(action);
    }

    private void writeAction(Runnable action) {
        executionBoundary.writeAction(action);
    }
}
