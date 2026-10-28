package de.oopexpert.security.adapters.inbound.cli;

import de.oopexpert.security.domain.model.exception.PasswordChangeRequiredException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.AuthorityType;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.SubjectType;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.AddRightToRoleCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateRoleCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.UserView;

import java.util.Locale;
import java.util.Scanner;

public final class SecurityCli {

    private final SecurityUseCase useCase;
    private final SecuredObjectId rootTarget;

    public SecurityCli(SecurityUseCase useCase, SecuredObjectId rootTarget) {
        this.useCase = useCase;
        this.rootTarget = rootTarget;
    }

    public void run() {
        printHelp();
        try (Scanner scanner = new Scanner(System.in)) {
            while (true) {
                System.out.print("security> ");
                if (!scanner.hasNextLine()) {
                    return;
                }
                String line = scanner.nextLine().trim();
                if (line.isEmpty()) {
                    continue;
                }
                if ("quit".equalsIgnoreCase(line) || "exit".equalsIgnoreCase(line)) {
                    return;
                }
                try {
                    execute(line.split("\\s+"));
                } catch (RuntimeException exception) {
                    System.out.println("Fehler: " + exception.getMessage());
                }
            }
        }
    }

    private void execute(String[] parts) {
        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "help" -> printHelp();
            case "users" -> printUsers();
            case "groups" -> printGroups();
            case "rights" -> printRights();
            case "roles" -> printRoles();
            case "create-user" -> createUser(parts);
            case "update-user" -> updateUser(parts);
            case "delete-user" -> deleteUser(parts);
            case "create-group" -> createGroup(parts);
            case "add-member" -> addMember(parts);
            case "remove-member" -> removeMember(parts);
            case "create-right" -> createRight(parts);
            case "create-role" -> createRole(parts);
            case "add-right" -> addRightToRole(parts);
            case "remove-right" -> removeRightFromRole(parts);
            case "grant" -> grant(parts);
            case "revoke" -> revoke(parts);
            case "permissions" -> printPermissions(parts);
            case "effective" -> printEffectivePermissions(parts);
            case "check" -> check(parts);
            case "login" -> login(parts);
            case "passwd" -> changePassword(parts);
            case "logout" -> {
                useCase.logout();
                System.out.println("Abgemeldet.");
            }
            case "whoami" -> printCurrentLogin();
            default -> System.out.println("Unbekannter Befehl. Nutze 'help'.");
        }
    }

    private void printUsers() {
        for (UserView user : useCase.getUsers()) {
            System.out.printf("user id=%d name=%s%n", user.id().value(), user.name());
        }
    }

    private void printGroups() {
        for (GroupView group : useCase.getGroups()) {
            System.out.printf("group id=%d name=%s members=%s%n",
                    group.id().value(),
                    group.name(),
                    group.members());
        }
    }

    private void printRights() {
        for (RightView right : useCase.getRights()) {
            System.out.printf("right id=%d name=%s%n", right.id().value(), right.name());
        }
    }

    private void printRoles() {
        for (RoleView role : useCase.getRoles()) {
            System.out.printf("role id=%d name=%s contained=%s%n",
                    role.id().value(),
                    role.name(),
                    role.containedRights());
        }
    }

    private void createUser(String[] parts) {
        requireArgs(parts, 3, "create-user <name> <password>");
        UserView user = useCase.createUser(new CreateUserCommand(parts[1], parts[2]));
        System.out.printf("user id=%d name=%s%n", user.id().value(), user.name());
    }

    private void updateUser(String[] parts) {
        requireArgs(parts, 3, "update-user <userId> <name> [password]");
        String password = parts.length > 3 ? parts[3] : null;
        UserView user = useCase.updateUser(new UpdateUserCommand(
                new UserId(Long.parseLong(parts[1])),
                parts[2],
                password));
        System.out.printf("user id=%d name=%s%n", user.id().value(), user.name());
    }

    private void deleteUser(String[] parts) {
        requireArgs(parts, 2, "delete-user <userId>");
        useCase.deleteUser(new UserId(Long.parseLong(parts[1])));
        System.out.println("Benutzer gelöscht.");
    }

    private void createGroup(String[] parts) {
        requireArgs(parts, 2, "create-group <name>");
        GroupView group = useCase.createGroup(new CreateGroupCommand(parts[1]));
        System.out.printf("group id=%d name=%s%n", group.id().value(), group.name());
    }

    private void addMember(String[] parts) {
        requireArgs(parts, 4, "add-member <groupId> <user|group> <memberId>");
        useCase.addMember(new AddMemberCommand(
                new GroupId(Long.parseLong(parts[1])),
                parseSubject(parts[2], parts[3])));
        System.out.println("Mitglied hinzugefügt.");
    }

    private void removeMember(String[] parts) {
        requireArgs(parts, 4, "remove-member <groupId> <user|group> <memberId>");
        useCase.removeMember(new RemoveMemberCommand(
                new GroupId(Long.parseLong(parts[1])),
                parseSubject(parts[2], parts[3])));
        System.out.println("Mitglied entfernt.");
    }

    private void createRight(String[] parts) {
        requireArgs(parts, 2, "create-right <name>");
        RightView right = useCase.createRight(new CreateRightCommand(parts[1]));
        System.out.printf("right id=%d name=%s%n", right.id().value(), right.name());
    }

    private void createRole(String[] parts) {
        requireArgs(parts, 2, "create-role <name>");
        RoleView role = useCase.createRole(new CreateRoleCommand(parts[1]));
        System.out.printf("role id=%d name=%s%n", role.id().value(), role.name());
    }

    private void addRightToRole(String[] parts) {
        requireArgs(parts, 4, "add-right <roleId> <right|role> <authorityId>");
        useCase.addRightToRole(new AddRightToRoleCommand(
                new RoleId(Long.parseLong(parts[1])),
                parseAuthority(parts[2], parts[3])));
        System.out.println("Recht zur Rolle hinzugefügt.");
    }

    private void removeRightFromRole(String[] parts) {
        requireArgs(parts, 4, "remove-right <roleId> <right|role> <authorityId>");
        useCase.removeRightFromRole(new RemoveRightFromRoleCommand(
                new RoleId(Long.parseLong(parts[1])),
                parseAuthority(parts[2], parts[3])));
        System.out.println("Recht aus Rolle entfernt.");
    }

    private void grant(String[] parts) {
        requireArgs(parts, 5, "grant <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]");
        SecuredObjectId target = parts.length >= 7
                ? new SecuredObjectId(Long.parseLong(parts[5]), parts[6])
                : rootTarget;
        PermissionView permission = useCase.grantPermission(new GrantPermissionCommand(
                parseSubject(parts[1], parts[2]),
                parseAuthority(parts[3], parts[4]),
                target));
        printPermission(permission);
    }

    private void revoke(String[] parts) {
        requireArgs(parts, 2, "revoke <permissionId>");
        useCase.revokePermission(new PermissionId(Long.parseLong(parts[1])));
        System.out.println("Permission entzogen.");
    }

    private void printPermissions(String[] parts) {
        requireArgs(parts, 3, "permissions <user|group> <subjectId>");
        SubjectId subjectId = parseSubject(parts[1], parts[2]);
        for (PermissionView permission : useCase.getPermissions(subjectId)) {
            printPermission(permission);
        }
    }

    private void printEffectivePermissions(String[] parts) {
        requireArgs(parts, 3, "effective <user|group> <subjectId>");
        SubjectId subjectId = parseSubject(parts[1], parts[2]);
        for (PermissionView permission : useCase.getEffectivePermissions(subjectId)) {
            printPermission(permission);
        }
    }

    private void check(String[] parts) {
        requireArgs(parts, 5, "check <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]");
        SecuredObjectId target = parts.length >= 7
                ? new SecuredObjectId(Long.parseLong(parts[5]), parts[6])
                : rootTarget;
        boolean permitted = useCase.hasPermission(
                parseSubject(parts[1], parts[2]),
                parseAuthority(parts[3], parts[4]),
                target);
        System.out.println(permitted ? "erlaubt" : "nicht erlaubt");
    }

    private void login(String[] parts) {
        requireArgs(parts, 3, "login <username> <password>");
        System.out.println("Angemeldet als " + useCase.login(new LoginCommand(parts[1], parts[2])).username());
        try {
            useCase.getUsers();
        } catch (PasswordChangeRequiredException exception) {
            System.out.println("Das Passwort muss geändert werden: passwd <altes> <neues>");
        }
    }

    private void changePassword(String[] parts) {
        requireArgs(parts, 3, "passwd <altes-passwort> <neues-passwort>");
        useCase.changeOwnPassword(new ChangeOwnPasswordCommand(parts[1], parts[2]));
        System.out.println("Passwort geändert.");
    }

    private void printCurrentLogin() {
        useCase.currentLogin().ifPresentOrElse(
                session -> System.out.println("Angemeldet als " + session.username()),
                () -> System.out.println("Nicht angemeldet."));
    }

    private void printPermission(PermissionView permission) {
        System.out.printf("permission id=%d subject=%s authority=%s target=%s%n",
                permission.id().value(),
                permission.subjectId(),
                permission.authorityId(),
                permission.target());
    }

    private SubjectId parseSubject(String type, String id) {
        SubjectType subjectType = switch (type.toLowerCase(Locale.ROOT)) {
            case "user" -> SubjectType.USER;
            case "group" -> SubjectType.GROUP;
            default -> throw new IllegalArgumentException("Subjekttyp muss 'user' oder 'group' sein.");
        };
        return new SubjectId(subjectType, Long.parseLong(id));
    }

    private AuthorityId parseAuthority(String type, String id) {
        AuthorityType authorityType = switch (type.toLowerCase(Locale.ROOT)) {
            case "right" -> AuthorityType.RIGHT;
            case "role" -> AuthorityType.ROLE;
            default -> throw new IllegalArgumentException("Rechtstyp muss 'right' oder 'role' sein.");
        };
        return new AuthorityId(authorityType, Long.parseLong(id));
    }

    private void requireArgs(String[] parts, int minimum, String usage) {
        if (parts.length < minimum) {
            throw new IllegalArgumentException("Aufruf: " + usage);
        }
    }

    private void printHelp() {
        System.out.println("""
                Befehle:
                  users | groups | rights | roles
                  create-user <name> <password>
                  update-user <userId> <name> [password]
                  delete-user <userId>
                  create-group <name>
                  add-member <groupId> <user|group> <memberId>
                  remove-member <groupId> <user|group> <memberId>
                  create-right <name>
                  create-role <name>
                  add-right <roleId> <right|role> <authorityId>
                  remove-right <roleId> <right|role> <authorityId>
                  grant <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
                  revoke <permissionId>
                  permissions <user|group> <subjectId>
                  effective <user|group> <subjectId>
                  check <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
                  login <username> <password>
                  passwd <altes-passwort> <neues-passwort>
                  logout | whoami
                  help | quit
                """);
    }
}
