package de.oopexpert.security.bootstrap;

import de.oopexpert.security.adapters.inbound.cli.SecurityCli;
import de.oopexpert.security.adapters.inbound.cli.SessionConfig;
import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

public final class SecurityBootstrap {

    private SecurityBootstrap() {
    }

    public static void main(String[] args) {
        int exitCode;
        try {
            exitCode = run(args);
        } catch (RuntimeException | Error failure) {
            if (!Arrays.asList(args).contains("--json")) {
                throw failure;
            }
            printError(true, args.length == 0 ? "cli" : args[args.length - 1],
                    "INTERNAL_ERROR", "Interner Fehler.");
            exitCode = 1;
        }
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    static int run(String[] args) {
        String configuredPassword = System.getenv("SECURITY_ADMIN_PASSWORD");
        List<String> arguments = new ArrayList<>(Arrays.asList(args));
        boolean json = arguments.remove("--json");
        boolean sessionMode = arguments.contains("--session");
        arguments.removeIf("--session"::equals);
        arguments.removeIf("--json"::equals);
        if (!arguments.isEmpty() && "session".equals(arguments.get(0))) {
            arguments.remove(0);
            sessionMode = true;
        }
        if (!arguments.isEmpty() && "config".equals(arguments.get(0))) {
            return runConfig(arguments, json);
        }
        String context = SessionConfig.currentContext();
        String jdbcUrl;
        try {
            jdbcUrl = sessionMode || !arguments.isEmpty()
                    ? configuredJdbcUrl(context)
                    : null;
        } catch (RuntimeException failure) {
            printError(json, arguments.isEmpty() ? "cli" : arguments.get(0), "CONFIGURATION_ERROR", failure.getMessage());
            return 1;
        }
        SecurityConfig config = SecurityConfig.defaults().withInitialAdminPassword(
                configuredPassword == null || configuredPassword.isBlank() ? null : configuredPassword);
        if (jdbcUrl != null && !jdbcUrl.isBlank()) {
            config = config.withDataSource(dataSource(jdbcUrl));
        }
        SecurityAssembly assembly;
        try {
            assembly = SecurityAssembly.create(config, json
                    ? de.oopexpert.security.adapters.outbound.system.SystemLoggerAudit.json(System.err)
                    : new de.oopexpert.security.adapters.outbound.system.SystemLoggerAudit());
        } catch (RuntimeException failure) {
            printError(json, arguments.isEmpty() ? "cli" : arguments.get(0), "STARTUP_ERROR", failure.getMessage());
            return 1;
        }
        if (json) {
            assembly.initialAdminPassword().ifPresent(password -> System.err.println(
                    "{\"type\":\"initial-admin-password\",\"username\":\"security_admin\",\"password\":"
                            + de.oopexpert.security.adapters.inbound.cli.JsonWriter.write(password) + "}"));
        }
        boolean demo = arguments.size() == 1 && "demo".equalsIgnoreCase(arguments.get(0));
        if (arguments.isEmpty() && !sessionMode) {
            if (!demo && configuredPassword == null && !json) {
                assembly.initialAdminPassword().ifPresent(password -> System.out.println(
                        "Initialpasswort für security_admin: " + password
                                + " (muss beim ersten Login geändert werden: login security_admin, danach passwd)"));
            }
            new SecurityCli(assembly.useCase(), assembly.rootTarget(), json).run();
            return 0;
        }
        if (demo) {
            SecurityDemo.run(assembly, json);
            return 0;
        }
        if (arguments.isEmpty()) {
            if (sessionMode) {
                try {
                    String token = SessionConfig.token();
                    assembly = assembly.withAuthenticatedSession(token);
                    printResult(json, true, "session", java.util.Map.of(
                            "currentContext", context,
                            "login", assembly.useCase().currentLogin().orElseThrow()));
                    return 0;
                } catch (RuntimeException failure) {
                    SessionConfig.clearToken();
                    printError(json, "session", "SESSION_REQUIRED", failure.getMessage());
                    return 1;
                }
            }
            if (!json) {
                new SecurityCli(assembly.useCase(), assembly.rootTarget()).run();
            } else {
                new SecurityCli(assembly.useCase(), assembly.rootTarget(), true).run();
            }
            return 0;
        }
        if (arguments.size() == 1 && arguments.get(0).startsWith("--")) {
            printError(json, "cli", "INVALID_ARGUMENT", "Befehl fehlt.");
            return 1;
        }

        String command = arguments.get(0);
        if ("login".equals(command) && sessionMode) {
            if (!json) assembly.initialAdminPassword().ifPresent(password -> System.err.println(
                    "Initialpasswort fuer security_admin: " + password));
            String username = arguments.size() >= 2 && !arguments.get(1).startsWith("--")
                    ? arguments.get(1) : System.getenv().getOrDefault("SECURITY_USERNAME", "security_admin");
            return loginSession(json, assembly, scannerInput(), username);
        }
        if (sessionMode && !"login".equals(command)) {
            String token;
            try {
                token = SessionConfig.token();
            } catch (RuntimeException failure) {
                printError(json, command, "SESSION_REQUIRED", failure.getMessage());
                return 1;
            }
            try {
                assembly = assembly.withAuthenticatedSession(token);
            } catch (RuntimeException failure) {
                SessionConfig.clearToken();
                printError(json, command, "SESSION_EXPIRED", failure.getMessage());
                return 1;
            }
        }
        if ("logout".equals(command) && sessionMode) {
            SessionConfig.tokenOptional().ifPresent(assembly::revokeSessionToken);
            SessionConfig.clearToken();
            printResult(json, true, command, java.util.Map.of("loggedOut", true));
            return 0;
        }
        SecurityCli cli = new SecurityCli(assembly.useCase(), assembly.rootTarget(), json,
                sessionMode ? assembly.sessionTokens().orElse(null) : null);
        return cli.runCommand(arguments, new Scanner(System.in), System.out);
    }

    private static Scanner scannerInput() {
        return new Scanner(System.in);
    }

    private static int loginSession(boolean json, SecurityAssembly assembly, Scanner scanner, String username) {
        String password;
        java.io.Console console = json ? null : System.console();
        if (console != null) {
            char[] chars = console.readPassword("Passwort fuer %s: ", username);
            password = new String(chars == null ? new char[0] : chars);
            if (chars != null) Arrays.fill(chars, '\0');
        } else {
            if (!json) System.err.print("Passwort fuer " + username + ": ");
            if (!scanner.hasNextLine()) {
                printError(json, "login", "PASSWORD_REQUIRED", "Passwort fehlt auf stdin.");
                return 1;
            }
            password = scanner.nextLine();
        }
        try {
            assembly.useCase().login(new de.oopexpert.security.ports.inbound.command.LoginCommand(username, password));
            String token = assembly.sessionTokens().orElseThrow().issueToken(java.time.Duration.ofHours(8));
            java.time.Instant expiresAt = java.time.Instant.now().plus(java.time.Duration.ofHours(8));
            SessionConfig.storeToken(token, expiresAt);
            printResult(json, true, "login", java.util.Map.of("username", username, "expiresAt", expiresAt.toString()));
            return 0;
        } catch (de.oopexpert.security.domain.model.exception.SecurityDomainException failure) {
            printError(json, "login", failure.getClass().getSimpleName(), failure.getMessage());
            return 1;
        } catch (RuntimeException failure) {
            printError(json, "login", "LOGIN_ERROR", failure.getMessage());
            return 1;
        } finally {
            password = "";
        }
    }

    private static int runConfig(List<String> arguments, boolean json) {
        try {
            if (arguments.size() < 2) throw new IllegalArgumentException("config <current-context|use-context|set-context>");
            Object result = switch (arguments.get(1)) {
                case "current-context" -> {
                    if (arguments.size() != 2) throw new IllegalArgumentException("config current-context");
                    yield java.util.Map.of("currentContext", SessionConfig.currentContext());
                }
                case "get-contexts" -> {
                    if (arguments.size() != 2) throw new IllegalArgumentException("config get-contexts");
                    yield java.util.Map.of(
                            "currentContext", SessionConfig.currentContext(),
                            "contexts", SessionConfig.contexts());
                }
                case "view" -> {
                    if (arguments.size() != 2) throw new IllegalArgumentException("config view");
                    yield SessionConfig.view();
                }
                case "use-context" -> {
                    if (arguments.size() != 3) throw new IllegalArgumentException("config use-context <name>");
                    SessionConfig.useContext(arguments.get(2));
                    yield java.util.Map.of("currentContext", arguments.get(2));
                }
                case "set-context" -> {
                    if (arguments.size() != 4) throw new IllegalArgumentException("config set-context <name> <jdbcUrl>");
                    SessionConfig.setContext(arguments.get(2), arguments.get(3));
                    yield java.util.Map.of("currentContext", arguments.get(2),
                            "jdbcUrl", redactCredentials(arguments.get(3)));
                }
                default -> throw new IllegalArgumentException("Unbekannter config-Befehl.");
            };
            if (json) {
                System.out.println(de.oopexpert.security.adapters.inbound.cli.JsonWriter.write(
                        java.util.Map.of("ok", true, "command", String.join(" ", arguments.subList(0, 2)), "data", result)));
            } else {
                System.out.println(result);
            }
            return 0;
        } catch (RuntimeException failure) {
            printError(json, "config", "INVALID_CONFIG", failure.getMessage());
            return 1;
        }
    }

    private static String configuredJdbcUrl(String context) {
        try {
            return SessionConfig.jdbcUrl();
        } catch (IllegalStateException missingContext) {
            String environmentUrl = System.getenv("SECURITY_JDBC_URL");
            if (environmentUrl != null && !environmentUrl.isBlank()) return environmentUrl;
            throw missingContext;
        }
    }

    private static DataSource dataSource(String url) {
        String user = System.getenv().getOrDefault("SECURITY_POSTGRES_USER", "security");
        String password = System.getenv().getOrDefault("SECURITY_POSTGRES_PASSWORD", "");
        return new DriverManagerDataSource(url, user, password);
    }

    private record DriverManagerDataSource(String url, String username, String password) implements DataSource {
        @Override public java.sql.Connection getConnection() throws java.sql.SQLException {
            return java.sql.DriverManager.getConnection(url, username, password);
        }
        @Override public java.sql.Connection getConnection(String user, String pass) throws java.sql.SQLException {
            return java.sql.DriverManager.getConnection(url, user, pass);
        }
        @Override public java.io.PrintWriter getLogWriter() { return null; }
        @Override public void setLogWriter(java.io.PrintWriter out) { }
        @Override public void setLoginTimeout(int seconds) { }
        @Override public int getLoginTimeout() { return 0; }
        @Override public java.util.logging.Logger getParentLogger() { return java.util.logging.Logger.getGlobal(); }
        @Override public <T> T unwrap(Class<T> iface) throws java.sql.SQLException {
            if (iface.isInstance(this)) return iface.cast(this);
            throw new java.sql.SQLException("Not a wrapper");
        }
        @Override public boolean isWrapperFor(Class<?> iface) { return iface.isInstance(this); }
    }

    private static void printResult(boolean json, boolean ok, String command, Object data) {
        if (json) {
            System.out.println(de.oopexpert.security.adapters.inbound.cli.JsonWriter.write(
                    java.util.Map.of("ok", ok, "command", command, "data", data)));
        } else {
            System.out.println(data);
        }
    }

    private static String redactCredentials(String value) {
        int scheme = value.indexOf("://");
        int at = value.indexOf('@', scheme + 3);
        return scheme >= 0 && at > scheme + 3
                ? value.substring(0, scheme + 3) + "***@" + value.substring(at + 1)
                : value;
    }

    private static void printError(boolean json, String command, String code, String message) {
        if (json) {
            System.out.println(de.oopexpert.security.adapters.inbound.cli.JsonWriter.write(
                    java.util.Map.of("ok", false, "command", command,
                            "error", java.util.Map.of("code", code, "message", message == null ? "" : message))));
        } else {
            System.err.println("Fehler: " + message);
        }
    }
}
