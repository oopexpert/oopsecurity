package de.oopexpert.security.adapters.inbound.cli;

import de.oopexpert.security.domain.model.exception.PasswordChangeRequiredException;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.exception.SecurityDomainException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.AuthorityType;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.RightId;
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
import de.oopexpert.security.ports.inbound.command.DeleteGroupCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRightCommand;
import de.oopexpert.security.ports.inbound.command.DeleteRoleCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import de.oopexpert.security.ports.inbound.command.RemoveMemberCommand;
import de.oopexpert.security.ports.inbound.command.RemoveRightFromRoleCommand;
import de.oopexpert.security.ports.inbound.command.RegisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.RenameGroupCommand;
import de.oopexpert.security.ports.inbound.command.RenameRightCommand;
import de.oopexpert.security.ports.inbound.command.RenameRoleCommand;
import de.oopexpert.security.ports.inbound.command.UnregisterSecuredObjectCommand;
import de.oopexpert.security.ports.inbound.command.UpdateUserCommand;
import de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand;
import de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.SetGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.command.ClearGrantableAuthoritiesCommand;
import de.oopexpert.security.ports.inbound.view.GroupView;
import de.oopexpert.security.ports.inbound.view.PermissionView;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.inbound.view.RoleView;
import de.oopexpert.security.ports.inbound.view.UserView;
import de.oopexpert.security.ports.inbound.view.RevokedUserCliSessionsView;
import de.oopexpert.security.ports.inbound.view.AllowedAuthorityView;
import de.oopexpert.security.ports.inbound.view.GrantableAuthoritiesView;
import de.oopexpert.security.ports.outbound.SessionTokenPort;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.List;
import java.util.Scanner;

public final class SecurityCli {

    private final SecurityUseCase useCase;
    private final SecuredObjectId rootTarget;
    private final PasswordPrompt passwordPrompt;
    private final boolean json;
    private final SessionTokenPort sessionTokens;
    private final boolean useSessionToken;
    private Object lastResult;

    private record CliSecuredObject(long id, String typeId) implements SecuredObject {

        @Override
        public long getId() {
            return id;
        }

        @Override
        public String getTypeId() {
            return typeId;
        }
    }

    public SecurityCli(SecurityUseCase useCase, SecuredObjectId rootTarget) {
        this(useCase, rootTarget, new ConsolePasswordPrompt(), false, null, false);
    }

    public SecurityCli(SecurityUseCase useCase, SecuredObjectId rootTarget, boolean json) {
        this(useCase, rootTarget, new ConsolePasswordPrompt(json), json, null, false);
    }

    SecurityCli(SecurityUseCase useCase, SecuredObjectId rootTarget, PasswordPrompt passwordPrompt) {
        this(useCase, rootTarget, passwordPrompt, false, null, false);
    }

    public SecurityCli(
            SecurityUseCase useCase,
            SecuredObjectId rootTarget,
            boolean json,
            SessionTokenPort sessionTokens) {
        this(useCase, rootTarget, new ConsolePasswordPrompt(json), json, sessionTokens, true);
    }

    SecurityCli(
            SecurityUseCase useCase,
            SecuredObjectId rootTarget,
            PasswordPrompt passwordPrompt,
            boolean json,
            SessionTokenPort sessionTokens,
            boolean useSessionToken) {
        this.useCase = useCase;
        this.rootTarget = rootTarget;
        this.passwordPrompt = passwordPrompt;
        this.json = json;
        this.sessionTokens = sessionTokens;
        this.useSessionToken = useSessionToken;
    }

    public void run() {
        run(new Scanner(System.in), System.out);
    }

    void run(Scanner scanner, PrintStream output) {
        if (json) {
            runJson(scanner, output);
            return;
        }
        printHelp(output);
        while (true) {
            output.print("security> ");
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
                execute(CliTokenizer.tokenize(line), scanner, output);
            } catch (NumberFormatException exception) {
                output.println("Fehler: ID muss eine gültige Zahl sein.");
            } catch (IllegalArgumentException exception) {
                output.println("Fehler: " + exception.getMessage());
            } catch (SecurityDomainException exception) {
                output.println("Fehler: " + exception.getMessage());
            } catch (RuntimeException exception) {
                output.println("Fehler: Interner Fehler.");
            }
        }
    }

    public int runCommand(List<String> arguments, Scanner scanner, PrintStream output) {
        String command = arguments.isEmpty() ? "" : arguments.get(0);
        try {
            if (arguments.isEmpty()) throw new IllegalArgumentException("Befehl fehlt.");
        if ("login".equals(command) && arguments.contains("--session") && sessionTokens == null) {
                throw new IllegalArgumentException("--session benoetigt eine PostgreSQL-Datenbank.");
            }
            lastResult = null;
            PrintStream commandOutput = json
                    ? new PrintStream(java.io.OutputStream.nullOutputStream())
                    : output;
            execute(arguments, scanner, commandOutput);
            if (json) {
                output.println(JsonWriter.write(java.util.Map.of(
                        "ok", true,
                        "command", command,
                        "data", lastResult == null ? java.util.Map.of() : lastResult)));
            }
            return 0;
        } catch (NumberFormatException exception) {
            return jsonFailure(command, "INVALID_ARGUMENT", "ID muss eine gültige Zahl sein.", output);
        } catch (SecurityDomainException exception) {
            return jsonFailure(command, exception.getClass().getSimpleName(), exception.getMessage(), output);
        } catch (IllegalArgumentException exception) {
            return jsonFailure(command, "INVALID_ARGUMENT", exception.getMessage(), output);
        } catch (RuntimeException exception) {
            return jsonFailure(command, "INTERNAL_ERROR", "Interner Fehler.", output);
        }
    }

    private int jsonFailure(String command, String code, String message, PrintStream output) {
        if (json) {
            output.println(JsonWriter.write(java.util.Map.of(
                    "ok", false,
                    "command", command,
                    "error", java.util.Map.of("code", code, "message", message == null ? "" : message))));
        } else {
            output.println("Fehler: " + message);
        }
        return 1;
    }

    private void runJson(Scanner scanner, PrintStream output) {
        while (scanner.hasNextLine()) {
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;
            try {
                runCommand(CliTokenizer.tokenize(line), scanner, output);
            } catch (RuntimeException failure) {
                jsonFailure("", "INVALID_ARGUMENT", failure.getMessage(), output);
            }
        }
    }

    private void execute(List<String> arguments, Scanner scanner, PrintStream output) {
        String[] parts = arguments.toArray(String[]::new);
        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "help" -> {
                printHelp(output);
                lastResult = java.util.Map.of("commands", List.of(
                        "users", "groups", "rights", "roles", "create-user", "update-user", "delete-user",
                        "create-group", "rename-group", "delete-group", "add-member", "remove-member",
                        "create-right", "rename-right", "delete-right", "create-role", "rename-role",
                        "delete-role", "add-right", "remove-right", "register-object", "unregister-object",
                        "grant", "revoke", "permissions", "effective", "check", "login", "passwd",
                        "revoke-user-sessions", "allowed-authorities", "grantable-authorities", "logout", "whoami", "config", "help", "quit"));
            }
            case "users" -> printUsers(output);
            case "groups" -> printGroups(output);
            case "rights" -> printRights(output);
            case "roles" -> printRoles(output);
            case "create-user" -> createUser(parts, scanner, output);
            case "update-user" -> updateUser(parts, scanner, output);
            case "delete-user" -> deleteUser(parts, output);
            case "revoke-user-sessions" -> revokeUserSessions(parts, output);
            case "create-group" -> createGroup(parts, output);
            case "rename-group" -> renameGroup(parts, output);
            case "delete-group" -> deleteGroup(parts, output);
            case "add-member" -> addMember(parts, output);
            case "remove-member" -> removeMember(parts, output);
            case "create-right" -> createRight(parts, output);
            case "rename-right" -> renameRight(parts, output);
            case "delete-right" -> deleteRight(parts, output);
            case "create-role" -> createRole(parts, output);
            case "rename-role" -> renameRole(parts, output);
            case "delete-role" -> deleteRole(parts, output);
            case "add-right" -> addRightToRole(parts, output);
            case "remove-right" -> removeRightFromRole(parts, output);
            case "register-object" -> registerSecuredObject(parts, output);
            case "unregister-object" -> unregisterSecuredObject(parts, output);
            case "grant" -> grant(parts, output);
            case "revoke" -> revoke(parts, output);
            case "permissions" -> printPermissions(parts, output);
            case "effective" -> printEffectivePermissions(parts, output);
            case "check" -> check(parts, output);
            case "allowed-authorities" -> allowedAuthorities(parts, output);
            case "grantable-authorities" -> grantableAuthorities(parts, output);
            case "login" -> login(parts, scanner, output);
            case "passwd" -> changePassword(parts, scanner, output);
            case "logout" -> logout(output);
            case "whoami" -> printCurrentLogin(output);
            case "config" -> config(parts, output);
            default -> throw new IllegalArgumentException("Unbekannter Befehl. Nutze 'help'.");
        }
    }

    private void logout(PrintStream output) {
        useCase.logout();
        lastResult = java.util.Map.of("loggedOut", true);
        output.println("Abgemeldet.");
    }

    private void printUsers(PrintStream output) {
        List<UserView> users = useCase.getUsers();
        lastResult = java.util.Map.of("users", users);
        for (UserView user : users) {
            output.printf("user id=%d name=%s%n", user.id().value(), user.name());
        }
    }

    private void printGroups(PrintStream output) {
        List<GroupView> groups = useCase.getGroups();
        lastResult = java.util.Map.of("groups", groups);
        for (GroupView group : groups) {
            output.printf("group id=%d name=%s members=%s%n",
                    group.id().value(),
                    group.name(),
                    group.members());
        }
    }

    private void printRights(PrintStream output) {
        List<RightView> rights = useCase.getRights();
        lastResult = java.util.Map.of("rights", rights);
        for (RightView right : rights) {
            output.printf("right id=%d name=%s%n", right.id().value(), right.name());
        }
    }

    private void printRoles(PrintStream output) {
        List<RoleView> roles = useCase.getRoles();
        lastResult = java.util.Map.of("roles", roles);
        for (RoleView role : roles) {
                output.printf("role id=%d name=%s contained=%s%n",
                    role.id().value(),
                    role.name(),
                    role.containedRights());
        }
    }

    private void createUser(String[] parts, Scanner scanner, PrintStream output) {
        requireExactArgs(parts, 2, "create-user <name>");
        char[] password = readPassword("Passwort: ", scanner, output);
        try {
            UserView user = useCase.createUser(new CreateUserCommand(parts[1], new String(password)));
            lastResult = user;
            output.printf("user id=%d name=%s%n", user.id().value(), user.name());
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void updateUser(String[] parts, Scanner scanner, PrintStream output) {
        if (parts.length != 3 && parts.length != 4) {
            throw new IllegalArgumentException("Aufruf: update-user <userId> <name> [--password]");
        }
        String password = null;
        if (parts.length > 3) {
            if (!"--password".equals(parts[3]) || parts.length != 4) {
                throw new IllegalArgumentException("Passwörter werden verdeckt abgefragt; verwende update-user <userId> <name> [--password].");
            }
            char[] passwordChars = readPassword("Neues Passwort: ", scanner, output);
            try {
                password = new String(passwordChars);
            } finally {
                Arrays.fill(passwordChars, '\0');
            }
        }
        UserView user = useCase.updateUser(new UpdateUserCommand(
                new UserId(parseLong(parts[1])),
                parts[2],
                password));
        lastResult = user;
        output.printf("user id=%d name=%s%n", user.id().value(), user.name());
    }

    private void deleteUser(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "delete-user <userId>");
        UserId id = new UserId(parseLong(parts[1]));
        useCase.deleteUser(id);
        lastResult = java.util.Map.of("deleted", true, "userId", id);
        output.println("Benutzer gelöscht.");
    }

    private void revokeUserSessions(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "revoke-user-sessions <userId>");
        UserId userId = new UserId(parseLong(parts[1]));
        RevokedUserCliSessionsView result = useCase.revokeUserCliSessions(
                new RevokeUserCliSessionsCommand(userId));
        if (useSessionToken && useCase.currentLogin().map(login -> login.userId().equals(userId)).orElse(false)) {
            SessionConfig.clearToken();
        }
        lastResult = java.util.Map.of("userId", result.userId(), "revokedCount", result.revokedCount());
        output.printf("%d CLI-Sitzungstoken widerrufen.%n", result.revokedCount());
    }

    private void createGroup(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "create-group <name>");
        GroupView group = useCase.createGroup(new CreateGroupCommand(parts[1]));
        lastResult = group;
        output.printf("group id=%d name=%s%n", group.id().value(), group.name());
    }

    private void renameGroup(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "rename-group <groupId> <newName>");
        GroupView group = useCase.renameGroup(new RenameGroupCommand(new GroupId(parseLong(parts[1])), parts[2]));
        lastResult = group;
        output.printf("group id=%d name=%s%n", group.id().value(), group.name());
    }

    private void deleteGroup(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "delete-group <groupId>");
        GroupId id = new GroupId(parseLong(parts[1]));
        useCase.deleteGroup(new DeleteGroupCommand(id));
        lastResult = java.util.Map.of("deleted", true, "groupId", id);
        output.println("Gruppe deaktiviert.");
    }

    private void addMember(String[] parts, PrintStream output) {
        requireArgs(parts, 4, "add-member <groupId> <user|group> <memberId>");
        SubjectId member = parseSubject(parts[2], parts[3]);
        useCase.addMember(new AddMemberCommand(new GroupId(parseLong(parts[1])), member));
        lastResult = java.util.Map.of("added", true, "groupId", parseLong(parts[1]), "member", member);
        output.println("Mitglied hinzugefügt.");
    }

    private void removeMember(String[] parts, PrintStream output) {
        requireArgs(parts, 4, "remove-member <groupId> <user|group> <memberId>");
        SubjectId member = parseSubject(parts[2], parts[3]);
        useCase.removeMember(new RemoveMemberCommand(new GroupId(parseLong(parts[1])), member));
        lastResult = java.util.Map.of("removed", true, "groupId", parseLong(parts[1]), "member", member);
        output.println("Mitglied entfernt.");
    }

    private void createRight(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "create-right <name>");
        RightView right = useCase.createRight(new CreateRightCommand(parts[1]));
        lastResult = right;
        output.printf("right id=%d name=%s%n", right.id().value(), right.name());
    }

    private void renameRight(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "rename-right <rightId> <newName>");
        RightView right = useCase.renameRight(new RenameRightCommand(new RightId(parseLong(parts[1])), parts[2]));
        lastResult = right;
        output.printf("right id=%d name=%s%n", right.id().value(), right.name());
    }

    private void deleteRight(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "delete-right <rightId>");
        RightId id = new RightId(parseLong(parts[1]));
        useCase.deleteRight(new DeleteRightCommand(id));
        lastResult = java.util.Map.of("deleted", true, "rightId", id);
        output.println("Recht deaktiviert.");
    }

    private void createRole(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "create-role <name>");
        RoleView role = useCase.createRole(new CreateRoleCommand(parts[1]));
        lastResult = role;
        output.printf("role id=%d name=%s%n", role.id().value(), role.name());
    }

    private void renameRole(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "rename-role <roleId> <newName>");
        RoleView role = useCase.renameRole(new RenameRoleCommand(new RoleId(parseLong(parts[1])), parts[2]));
        lastResult = role;
        output.printf("role id=%d name=%s%n", role.id().value(), role.name());
    }

    private void deleteRole(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "delete-role <roleId>");
        RoleId id = new RoleId(parseLong(parts[1]));
        useCase.deleteRole(new DeleteRoleCommand(id));
        lastResult = java.util.Map.of("deleted", true, "roleId", id);
        output.println("Rolle deaktiviert.");
    }

    private void addRightToRole(String[] parts, PrintStream output) {
        requireArgs(parts, 4, "add-right <roleId> <right|role> <authorityId>");
        AuthorityId authority = parseAuthority(parts[2], parts[3]);
        useCase.addRightToRole(new AddRightToRoleCommand(new RoleId(parseLong(parts[1])), authority));
        lastResult = java.util.Map.of("added", true, "roleId", parseLong(parts[1]), "authority", authority);
        output.println("Recht zur Rolle hinzugefügt.");
    }

    private void removeRightFromRole(String[] parts, PrintStream output) {
        requireArgs(parts, 4, "remove-right <roleId> <right|role> <authorityId>");
        AuthorityId authority = parseAuthority(parts[2], parts[3]);
        useCase.removeRightFromRole(new RemoveRightFromRoleCommand(new RoleId(parseLong(parts[1])), authority));
        lastResult = java.util.Map.of("removed", true, "roleId", parseLong(parts[1]), "authority", authority);
        output.println("Recht aus Rolle entfernt.");
    }

    private void registerSecuredObject(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "register-object <id> <typeId>");
        CliSecuredObject object = new CliSecuredObject(parseLong(parts[1]), parts[2]);
        useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object));
        lastResult = java.util.Map.of("registered", true, "id", object.id(), "typeId", object.typeId());
        output.printf("SecuredObject registriert: %s#%d%n", object.typeId(), object.id());
    }

    private void unregisterSecuredObject(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "unregister-object <id> <typeId>");
        SecuredObjectId securedObjectId = new SecuredObjectId(parseLong(parts[1]), parts[2]);
        useCase.unregisterSecuredObject(new UnregisterSecuredObjectCommand(securedObjectId));
        lastResult = java.util.Map.of("unregistered", true, "id", securedObjectId.id(), "typeId", securedObjectId.typeId());
        output.printf("SecuredObject entfernt: %s#%d%n", securedObjectId.typeId(), securedObjectId.id());
    }

    private void grant(String[] parts, PrintStream output) {
        requireArgs(parts, 5, "grant <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]");
        SecuredObjectId target = parts.length >= 7
                ? new SecuredObjectId(parseLong(parts[5]), parts[6])
                : rootTarget;
        PermissionView permission = useCase.grantPermission(new GrantPermissionCommand(
                parseSubject(parts[1], parts[2]),
                parseAuthority(parts[3], parts[4]),
                target));
        lastResult = permission;
        printPermission(permission, output);
    }

    private void allowedAuthorities(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "allowed-authorities <typeId> [set [right|role <authorityId> ...]]");
        if (parts.length == 2) {
            printAllowedAuthorities(parts[1], output);
            return;
        }
        if (parts.length == 3 && "set".equalsIgnoreCase(parts[2])) {
            useCase.setAllowedAuthorities(new SetAllowedAuthoritiesCommand(parts[1], java.util.Set.of()));
            lastResult = java.util.Map.of("typeId", parts[1], "authorities", List.of());
            output.println("Freigegebene Authorities entfernt.");
            return;
        }
        if ("list".equalsIgnoreCase(parts[2])) {
            requireExactArgs(parts, 3, "allowed-authorities <typeId> list");
            printAllowedAuthorities(parts[1], output);
            return;
        }
        if (!"set".equalsIgnoreCase(parts[2])) {
            throw new IllegalArgumentException("Verwende 'list' oder 'set' fuer allowed-authorities.");
        }
        int firstPair = 3;
        if ((parts.length - firstPair) % 2 != 0) {
            throw new IllegalArgumentException("Authorities muessen als Typ-ID-Paare angegeben werden.");
        }
        java.util.Set<AuthorityId> authorityIds = new java.util.LinkedHashSet<>();
        for (int index = firstPair; index < parts.length; index += 2) {
            authorityIds.add(parseAuthority(parts[index], parts[index + 1]));
        }
        useCase.setAllowedAuthorities(new SetAllowedAuthoritiesCommand(parts[1], authorityIds));
        lastResult = java.util.Map.of("typeId", parts[1], "authorityIds", authorityIds);
        output.println("Freigegebene Authorities gespeichert.");
    }

    private void printAllowedAuthorities(String typeId, PrintStream output) {
        List<AllowedAuthorityView> authorities = useCase.getAllowedAuthorities(typeId);
        lastResult = java.util.Map.of("typeId", typeId, "authorities", authorities);
        for (AllowedAuthorityView authority : authorities) {
            output.printf("%s id=%d name=%s%n", authority.authorityId().type().name().toLowerCase(Locale.ROOT),
                    authority.authorityId().value(), authority.name());
        }
    }

    private void grantableAuthorities(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "grantable-authorities <typeId> [list|set <roleId> [right|role <authorityId> ...]|clear <roleId>]");
        if (parts.length == 2 || (parts.length == 3 && "list".equalsIgnoreCase(parts[2]))) {
            if (parts.length == 3) {
                requireExactArgs(parts, 3, "grantable-authorities <typeId> list");
            }
            printGrantableAuthorities(parts[1], output);
            return;
        }
        if ("clear".equalsIgnoreCase(parts[2])) {
            requireExactArgs(parts, 4, "grantable-authorities <typeId> clear <roleId>");
            long roleId = parseLong(parts[3]);
            useCase.clearGrantableAuthorities(new ClearGrantableAuthoritiesCommand(new RoleId(roleId), parts[1]));
            lastResult = java.util.Map.of("typeId", parts[1], "roleId", roleId, "cleared", true);
            output.println("Vergabegrenze entfernt.");
            return;
        }
        if (!"set".equalsIgnoreCase(parts[2])) {
            throw new IllegalArgumentException("Verwende 'list', 'set' oder 'clear' fuer grantable-authorities.");
        }
        requireArgs(parts, 4, "grantable-authorities <typeId> set <roleId> [right|role <authorityId> ...]");
        long roleId = parseLong(parts[3]);
        int firstPair = 4;
        if ((parts.length - firstPair) % 2 != 0) {
            throw new IllegalArgumentException("Autoritaeten muessen als Typ-ID-Paare angegeben werden.");
        }
        java.util.Set<AuthorityId> authorityIds = new java.util.LinkedHashSet<>();
        for (int index = firstPair; index < parts.length; index += 2) {
            authorityIds.add(parseAuthority(parts[index], parts[index + 1]));
        }
        useCase.setGrantableAuthorities(new SetGrantableAuthoritiesCommand(
                new RoleId(roleId), parts[1], authorityIds));
        lastResult = java.util.Map.of("typeId", parts[1], "roleId", roleId, "authorityIds", authorityIds);
        output.println("Vergabegrenze gespeichert.");
    }

    private void printGrantableAuthorities(String typeId, PrintStream output) {
        List<GrantableAuthoritiesView> configurations = useCase.getGrantableAuthorities(typeId);
        lastResult = java.util.Map.of("typeId", typeId, "configurations", configurations);
        for (GrantableAuthoritiesView configuration : configurations) {
            output.printf("Rolle %s id=%d:%n", configuration.holderRoleName(), configuration.holderRoleId().value());
            for (AllowedAuthorityView authority : configuration.authorities()) {
                output.printf("  %s id=%d name=%s%n", authority.authorityId().type().name().toLowerCase(Locale.ROOT),
                        authority.authorityId().value(), authority.name());
            }
        }
    }

    private void revoke(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "revoke <permissionId>");
        PermissionId id = new PermissionId(parseLong(parts[1]));
        useCase.revokePermission(id);
        lastResult = java.util.Map.of("revoked", true, "permissionId", id);
        output.println("Permission entzogen.");
    }

    private void printPermissions(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "permissions <user|group> <subjectId>");
        SubjectId subjectId = parseSubject(parts[1], parts[2]);
        List<PermissionView> permissions = useCase.getPermissions(subjectId);
        lastResult = java.util.Map.of("subject", subjectId, "permissions", permissions);
        for (PermissionView permission : permissions) {
            printPermission(permission, output);
        }
    }

    private void printEffectivePermissions(String[] parts, PrintStream output) {
        requireArgs(parts, 3, "effective <user|group> <subjectId>");
        SubjectId subjectId = parseSubject(parts[1], parts[2]);
        List<PermissionView> permissions = useCase.getEffectivePermissions(subjectId);
        lastResult = java.util.Map.of("subject", subjectId, "permissions", permissions);
        for (PermissionView permission : permissions) {
            printPermission(permission, output);
        }
    }

    private void check(String[] parts, PrintStream output) {
        requireArgs(parts, 5, "check <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]");
        SecuredObjectId target = parts.length >= 7
                ? new SecuredObjectId(parseLong(parts[5]), parts[6])
                : rootTarget;
        boolean permitted = useCase.hasPermission(
                parseSubject(parts[1], parts[2]),
                parseAuthority(parts[3], parts[4]),
                target);
        lastResult = java.util.Map.of("permitted", permitted);
        output.println(permitted ? "erlaubt" : "nicht erlaubt");
    }

    private void login(String[] parts, Scanner scanner, PrintStream output) {
        if (parts.length != 2 && !(useSessionToken && parts.length == 3 && "--session".equals(parts[2]))) {
            throw new IllegalArgumentException("Aufruf: login <username> [--session]");
        }
        char[] password = readPassword("Passwort: ", scanner, output);
        String username;
        String secret = new String(password);
        try {
            username = useCase.login(new LoginCommand(parts[1], secret)).username();
        } finally {
            Arrays.fill(password, '\0');
            secret = "";
        }
        lastResult = java.util.Map.of("username", username);
        if (useSessionToken && sessionTokens != null) {
            java.time.Instant expiresAt = java.time.Instant.now().plus(java.time.Duration.ofHours(8));
            String issuedToken = sessionTokens.issueToken(java.time.Duration.ofHours(8));
            SessionConfig.storeToken(issuedToken, expiresAt);
            lastResult = java.util.Map.of("username", username, "expiresAt", expiresAt.toString());
        }
        if (!json) output.println("Angemeldet als " + username);
        try {
            useCase.getUsers();
        } catch (PasswordChangeRequiredException exception) {
            if (!json) output.println("Das Passwort muss geändert werden: passwd");
        }
    }

    private void changePassword(String[] parts, Scanner scanner, PrintStream output) {
        requireExactArgs(parts, 1, "passwd");
        char[] oldPassword = readPassword("Altes Passwort: ", scanner, output);
        char[] newPassword = null;
        String oldSecret = null;
        String newSecret = null;
        try {
            newPassword = readPassword("Neues Passwort: ", scanner, output);
            oldSecret = new String(oldPassword);
            newSecret = new String(newPassword);
            useCase.changeOwnPassword(new ChangeOwnPasswordCommand(oldSecret, newSecret));
            if (sessionTokens != null && useSessionToken) {
                String previousToken = SessionConfig.tokenOptional().orElse(null);
                java.time.Instant expiresAt = java.time.Instant.now().plus(java.time.Duration.ofHours(8));
                String refreshedToken = sessionTokens.issueToken(java.time.Duration.ofHours(8));
                try {
                    SessionConfig.storeToken(refreshedToken, expiresAt);
                } catch (RuntimeException failure) {
                    sessionTokens.revoke(refreshedToken);
                    throw failure;
                }
                if (previousToken != null) {
                    sessionTokens.revoke(previousToken);
                }
            }
            lastResult = java.util.Map.of("changed", true);
            if (!json) output.println("Passwort geändert.");
        } finally {
            Arrays.fill(oldPassword, '\0');
            oldSecret = null;
            if (newPassword != null) {
                Arrays.fill(newPassword, '\0');
            }
            newSecret = null;
        }
    }

    private void printCurrentLogin(PrintStream output) {
        lastResult = useCase.currentLogin()
                .<Object>map(session -> java.util.Map.of("loggedIn", true, "session", session))
                .orElseGet(() -> java.util.Map.of("loggedIn", false));
        if (json) return;
        useCase.currentLogin().ifPresentOrElse(
                session -> output.println("Angemeldet als " + session.username()),
                () -> output.println("Nicht angemeldet."));
    }

    private void config(String[] parts, PrintStream output) {
        requireArgs(parts, 2, "config <current-context|use-context|set-context>");
        switch (parts[1]) {
            case "current-context" -> {
                requireExactArgs(parts, 2, "config current-context");
                String context = SessionConfig.currentContext();
                lastResult = java.util.Map.of("currentContext", context);
                if (!json) output.println(context);
            }
            case "get-contexts" -> {
                requireExactArgs(parts, 2, "config get-contexts");
                lastResult = SessionConfig.contexts();
                if (!json) for (String context : SessionConfig.contexts()) {
                    output.println((context.equals(SessionConfig.currentContext()) ? "* " : "  ") + context);
                }
            }
            case "view" -> {
                requireExactArgs(parts, 2, "config view");
                lastResult = SessionConfig.view();
                if (!json) output.println(JsonWriter.write(lastResult));
            }
            case "use-context" -> {
                requireExactArgs(parts, 3, "config use-context <name>");
                SessionConfig.useContext(parts[2]);
                lastResult = java.util.Map.of("currentContext", parts[2]);
                if (!json) output.println(parts[2]);
            }
            case "set-context" -> {
                requireExactArgs(parts, 4, "config set-context <name> <jdbcUrl>");
                SessionConfig.setContext(parts[2], parts[3]);
                lastResult = java.util.Map.of("context", parts[2], "jdbcUrl", redactJdbcCredentials(parts[3]));
            }
            default -> throw new IllegalArgumentException("Unbekannter config-Befehl.");
        }
    }

    private String redactJdbcCredentials(String url) {
        int scheme = url.indexOf("://");
        int at = url.indexOf('@', scheme + 3);
        return scheme >= 0 && at > scheme + 3
                ? url.substring(0, scheme + 3) + "***@" + url.substring(at + 1)
                : url;
    }

    private void printPermission(PermissionView permission, PrintStream output) {
        output.printf("permission id=%d subject=%s authority=%s target=%s%n",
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
        return new SubjectId(subjectType, parseLong(id));
    }

    private AuthorityId parseAuthority(String type, String id) {
        AuthorityType authorityType = switch (type.toLowerCase(Locale.ROOT)) {
            case "right" -> AuthorityType.RIGHT;
            case "role" -> AuthorityType.ROLE;
            default -> throw new IllegalArgumentException("Rechtstyp muss 'right' oder 'role' sein.");
        };
        return new AuthorityId(authorityType, parseLong(id));
    }

    private long parseLong(String value) {
        return Long.parseLong(value);
    }

    private char[] readPassword(String prompt, Scanner scanner, PrintStream output) {
        return passwordPrompt.readPassword(prompt, scanner, output);
    }

    private void requireArgs(String[] parts, int minimum, String usage) {
        if (parts.length < minimum) {
            throw new IllegalArgumentException("Aufruf: " + usage);
        }
    }

    private void requireExactArgs(String[] parts, int expected, String usage) {
        if (parts.length != expected) {
            throw new IllegalArgumentException("Aufruf: " + usage);
        }
    }

    private void printHelp(PrintStream output) {
        output.println("""
                Befehle:
                  users | groups | rights | roles
                  create-user <name>
                  update-user <userId> <name> [--password]
                  delete-user <userId>
                  create-group <name>
                  rename-group <groupId> <newName>
                  delete-group <groupId>
                  add-member <groupId> <user|group> <memberId>
                  remove-member <groupId> <user|group> <memberId>
                  create-right <name>
                  rename-right <rightId> <newName>
                  delete-right <rightId>
                  create-role <name>
                  rename-role <roleId> <newName>
                  delete-role <roleId>
                  add-right <roleId> <right|role> <authorityId>
                  remove-right <roleId> <right|role> <authorityId>
                  register-object <id> <typeId>
                  unregister-object <id> <typeId>
                  allowed-authorities <typeId> [set [right|role <authorityId> ...]]
                  grantable-authorities <typeId> [list|set <roleId> [right|role <authorityId> ...]|clear <roleId>]
                  grant <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
                  revoke <permissionId>
                  permissions <user|group> <subjectId>
                  effective <user|group> <subjectId>
                  check <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
                  login <username>
                  revoke-user-sessions <userId>
                  passwd
                  logout | whoami
                  help | quit
                """);
    }
}
