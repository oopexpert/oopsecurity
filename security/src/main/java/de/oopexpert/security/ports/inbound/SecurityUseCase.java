package de.oopexpert.security.ports.inbound;

import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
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
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand;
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

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface SecurityUseCase {

    UserView createUser(CreateUserCommand command);

    UserView updateUser(UpdateUserCommand command);

    void deleteUser(UserId userId);

    RevokedUserCliSessionsView revokeUserCliSessions(RevokeUserCliSessionsCommand command);

    Optional<UserView> getUser(UserId userId);

    List<UserView> getUsers();

    GroupView createGroup(CreateGroupCommand command);

    GroupView renameGroup(RenameGroupCommand command);

    void deleteGroup(DeleteGroupCommand command);

    Optional<GroupView> getGroup(GroupId groupId);

    List<GroupView> getGroups();

    void addMember(AddMemberCommand command);

    void removeMember(RemoveMemberCommand command);

    RightView createRight(CreateRightCommand command);

    RightView renameRight(RenameRightCommand command);

    void deleteRight(DeleteRightCommand command);

    Optional<RightView> getRight(RightId rightId);

    List<RightView> getRights();

    RoleView createRole(CreateRoleCommand command);

    RoleView renameRole(RenameRoleCommand command);

    void deleteRole(DeleteRoleCommand command);

    Optional<RoleView> getRole(RoleId roleId);

    List<RoleView> getRoles();

    Map<String, RoleView> getRolesAsMap();

    void addRightToRole(AddRightToRoleCommand command);

    void removeRightFromRole(RemoveRightFromRoleCommand command);

    void registerSecuredObject(RegisterSecuredObjectCommand command);

    void unregisterSecuredObject(UnregisterSecuredObjectCommand command);

    PermissionView grantPermission(GrantPermissionCommand command);

    void revokePermission(PermissionId permissionId);

    Optional<PermissionView> getPermission(SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target);

    List<PermissionView> getPermissions(SubjectId subjectId);

    List<PermissionView> getEffectivePermissions(SubjectId subjectId);

    boolean hasPermission(SubjectId subjectId, AuthorityId authorityId, SecuredObjectId target);

    List<SecuredObjectView> getPermittedSecuredObjects(
            SubjectId subjectId,
            AuthorityId authorityId,
            Class<? extends SecuredObject> securedObjectType);

    List<UserView> getUsersWithAuthority(AuthorityId authorityId, SecuredObjectId target);

    List<AllowedAuthorityView> getAllowedAuthorities(String typeId);

    /** Replaces the exact set allowed for the secured-object type; roles and rights are independent IDs. */
    void setAllowedAuthorities(SetAllowedAuthoritiesCommand command);

    /**
     * Liefert konfigurierte Vergabegrenzen fuer einen gesicherten Objekttyp. Eine leere Ergebnisliste bedeutet,
     * dass nichts konfiguriert ist, nicht dass Vergaben gesperrt sind. Nur Wurzel-Administratoren duerfen Grenzen
     * konfigurieren.
     */
    List<GrantableAuthoritiesView> getGrantableAuthorities(String typeId);

    /**
     * Ersetzt die Vergabegrenze einer Halterrolle fuer einen gesicherten Objekttyp. Eine leere Autoritaetenliste
     * sperrt Vergaben durch diese Halterrolle. Eine nicht konfigurierte Halterrolle, die {@code PERMISSION_GRANT}
     * oder {@code PERMISSION_REVOKE} direkt oder ueber verschachtelte Rollen enthaelt, bleibt unbeschraenkt.
     * Haelt ein Akteur sowohl diese unkonfigurierte Rolle als auch eine konfigurierte Rolle (z. B. Manager mit
     * Grenze Inspector), hebt die unkonfigurierte Rolle die konfigurierte Obergrenze auf (fail-open). Nur
     * Wurzel-Administratoren duerfen konfigurieren.
     */
    void setGrantableAuthorities(SetGrantableAuthoritiesCommand command);

    /**
     * Entfernt die Vergabegrenze der Halterrolle fuer diesen Typ. Die Rolle ist danach unbeschraenkt; konfigurieren
     * duerfen nur Wurzel-Administratoren.
     */
    void clearGrantableAuthorities(ClearGrantableAuthoritiesCommand command);

    LoginSessionView login(LoginCommand command);

    Optional<LoginSessionView> currentLogin();

    void changeOwnPassword(ChangeOwnPasswordCommand command);

    void logout();
}
