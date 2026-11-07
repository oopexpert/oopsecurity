package de.oopexpert.security.adapters.outbound.postgres;

import de.oopexpert.security.adapters.inbound.cli.SessionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.postgresql.ds.PGSimpleDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfSystemProperty(named = "security.postgres.tests", matches = "true")
class PostgresCliProcessIntegrationTest {

    private static final String JDBC_URL = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_URL", "jdbc:postgresql://localhost:55433/security_it");
    private static final String JDBC_USER = System.getenv().getOrDefault("SECURITY_POSTGRES_USER", "security");
    private static final String JDBC_PASSWORD = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_PASSWORD", "security-local-test");
    private static final String INITIAL_PASSWORD = "cli-process-initial";
    private static final String CHANGED_PASSWORD = "cli-process-changed";
    private static Path configPath;
    private static String previousConfigPath;

    @BeforeEach
    void resetSchemaAndCliConfig() throws SQLException, IOException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }
        if (configPath != null) Files.deleteIfExists(configPath);
        configPath = Files.createTempFile("security-cli-config", ".properties");
        Files.deleteIfExists(configPath);
        previousConfigPath = System.getProperty("security.config");
        System.setProperty("security.config", configPath.toString());
        SessionConfig.setContext("process-test", JDBC_URL);
    }

    @Test
    void loginThenCommandsAndLogoutWorkAcrossSeparateOperatingSystemProcesses() throws Exception {
        ProcessResult login = invoke("--json", "--session", "login", "security_admin", INITIAL_PASSWORD + "\n");
        assertEquals(0, login.exitCode(), login.stderr() + "\n" + login.stdout());
        assertJsonEnvelope(login.stdout(), true);
        assertJsonLines(login.stderr());
        assertFalse(login.stderr().contains("Passwort fuer"));
        assertTrue(login.stderr().contains("\"type\":\"initial-admin-password\""));
        assertFalse(login.stdout().contains(INITIAL_PASSWORD));

        ProcessResult changePassword = invoke("--json", "--session", "passwd",
                INITIAL_PASSWORD + "\n" + CHANGED_PASSWORD + "\n");
        assertEquals(0, changePassword.exitCode(), changePassword.stderr());
        assertJsonEnvelope(changePassword.stdout(), true);
        assertJsonLines(changePassword.stderr());

        ProcessResult createUser = invoke("--json", "--session", "create-user", "cli_user", "cli-user-secret\n");
        assertEquals(0, createUser.exitCode(), createUser.stderr());
        assertJsonEnvelope(createUser.stdout(), true);
        assertJsonLines(createUser.stderr());
        assertTrue(createUser.stdout().contains("\"name\":\"cli_user\""));
        assertFalse(createUser.stdout().contains("cli-user-secret"));

        ProcessResult users = invoke("--json", "--session", "users", "");
        assertEquals(0, users.exitCode(), users.stderr());
        assertJsonEnvelope(users.stdout(), true);
        assertJsonLines(users.stderr());
        assertTrue(users.stdout().contains("\"name\":\"cli_user\""));

        ProcessResult badCommand = invoke("--json", "--session", "does-not-exist", "");
        assertEquals(1, badCommand.exitCode());
        assertJsonEnvelope(badCommand.stdout(), false);
        assertJsonLines(badCommand.stderr());

        ProcessResult configView = invoke("--json", "config", "view", "");
        assertEquals(0, configView.exitCode(), configView.stderr());
        assertJsonEnvelope(configView.stdout(), true);
        assertFalse(configView.stdout().contains("bearer"));
        assertFalse(configView.stdout().contains(JDBC_PASSWORD));

        ProcessResult logout = invoke("--json", "--session", "logout", "");
        assertEquals(0, logout.exitCode(), logout.stderr());
        assertJsonEnvelope(logout.stdout(), true);
        assertJsonLines(logout.stderr());

        ProcessResult unauthorized = invoke("--json", "--session", "users", "");
        assertEquals(1, unauthorized.exitCode());
        assertJsonEnvelope(unauthorized.stdout(), false);
        assertJsonLines(unauthorized.stderr());
    }

    @Test
    void demoUsesJsonResultAndJsonAuditEventsWhenJsonModeIsEnabled() throws Exception {
        ProcessResult demo = invoke("--json", "demo", "");

        assertEquals(0, demo.exitCode(), demo.stderr() + "\n" + demo.stdout());
        assertJsonEnvelope(demo.stdout(), true);
        assertTrue(demo.stdout().contains("\"command\":\"demo\""));
        assertTrue(demo.stdout().contains("\"aliceCanRead\":true"));
        assertJsonLines(demo.stderr());
        assertFalse(demo.stdout().contains("Angemeldet als"));
        assertFalse(demo.stdout().contains("alice darf READ"));
    }

    @Test
    void revokesAllCliTokensForUserAcrossSeparateProcesses() throws Exception {
        ProcessResult login = invoke("--json", "--session", "login", "security_admin", INITIAL_PASSWORD + "\n");
        assertEquals(0, login.exitCode(), login.stderr());
        ProcessResult changePassword = invoke("--json", "--session", "passwd",
                INITIAL_PASSWORD + "\n" + CHANGED_PASSWORD + "\n");
        assertEquals(0, changePassword.exitCode(), changePassword.stderr());

        ProcessResult createUser = invoke("--json", "--session", "create-user", "revoke_user", "revoke-user-secret\n");
        assertEquals(0, createUser.exitCode(), createUser.stderr());
        assertTrue(createUser.stdout().contains("\"value\":2"), createUser.stdout());

        ProcessResult createUserContext = invoke("--json", "config", "set-context", "revoke-user", JDBC_URL, "");
        assertEquals(0, createUserContext.exitCode(), createUserContext.stderr());
        ProcessResult userLogin = invoke("--json", "--session", "login", "revoke_user", "revoke-user-secret\n");
        assertEquals(0, userLogin.exitCode(), userLogin.stderr());
        ProcessResult switchToAdminContext = invoke("--json", "config", "use-context", "process-test", "");
        assertEquals(0, switchToAdminContext.exitCode(), switchToAdminContext.stderr());

        ProcessResult revoke = invoke("--json", "--session", "revoke-user-sessions", "2", "");
        assertEquals(0, revoke.exitCode(), revoke.stderr());
        assertTrue(revoke.stdout().contains("\"revokedCount\":1"), revoke.stdout());

        ProcessResult switchToRevokedUserContext = invoke("--json", "config", "use-context", "revoke-user", "");
        assertEquals(0, switchToRevokedUserContext.exitCode(), switchToRevokedUserContext.stderr());
        ProcessResult revokedUserCall = invoke("--json", "--session", "users", "");
        assertEquals(1, revokedUserCall.exitCode());
        assertJsonEnvelope(revokedUserCall.stdout(), false);

        ProcessResult switchBackToAdminContext = invoke("--json", "config", "use-context", "process-test", "");
        assertEquals(0, switchBackToAdminContext.exitCode(), switchBackToAdminContext.stderr());
        ProcessResult adminCall = invoke("--json", "--session", "users", "");
        assertEquals(0, adminCall.exitCode(), adminCall.stderr());
        assertJsonEnvelope(adminCall.stdout(), true);
    }

    private static ProcessResult invoke(String... commandAndInput) throws Exception {
        String input = commandAndInput[commandAndInput.length - 1];
        List<String> command = new ArrayList<>();
        ProcessBuilder builder;
        Path launcher = Path.of(System.getProperty("user.dir"), "security.cmd");
        boolean useLauncher = Files.exists(launcher)
                && System.getProperty("os.name", "").toLowerCase().contains("windows");
        if (useLauncher) {
            List<String> launcherCommand = new ArrayList<>();
            launcherCommand.add("cmd.exe");
            launcherCommand.add("/c");
            launcherCommand.add(launcher.toString());
            launcherCommand.add("--json");
            launcherCommand.addAll(List.of(commandAndInput).subList(0, commandAndInput.length - 1));
            builder = new ProcessBuilder(launcherCommand);
        } else {
            String javaExecutable = System.getProperty("os.name", "").toLowerCase().contains("windows")
                    ? "java.exe" : "java";
            command.add(Path.of(System.getProperty("java.home"), "bin", javaExecutable).toString());
            command.add("-Dsecurity.config=" + configPath);
            command.add("-cp");
            command.add(testClasspath());
            command.add("de.oopexpert.security.bootstrap.SecurityBootstrap");
            for (int index = 0; index < commandAndInput.length - 1; index++) {
                command.add(commandAndInput[index]);
            }
            builder = new ProcessBuilder(command);
        }
        if (useLauncher) {
            builder.environment().put("SECURITY_CONFIG", configPath.toString());
            builder.environment().put("SECURITY_POSTGRES_DRIVER", Path.of(
                    org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        }
        Map<String, String> environment = builder.environment();
        environment.put("SECURITY_POSTGRES_USER", JDBC_USER);
        environment.put("SECURITY_POSTGRES_PASSWORD", JDBC_PASSWORD);
        environment.put("SECURITY_ADMIN_PASSWORD", INITIAL_PASSWORD);
        Process process = builder.start();
        try (var stdin = process.getOutputStream()) {
            stdin.write(input.getBytes(StandardCharsets.UTF_8));
        }
        int exitCode = process.waitFor();
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        return new ProcessResult(exitCode, stdout, stderr);
    }

    private static String testClasspath() throws Exception {
        String surefireClasspath = System.getProperty("surefire.test.class.path");
        if (surefireClasspath != null && !surefireClasspath.isBlank()) return surefireClasspath;
        String classpath = System.getProperty("java.class.path");
        if (!classpath.contains("postgresql")) {
            var driverResource = org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation();
            classpath += java.io.File.pathSeparator + Path.of(driverResource.toURI());
        }
        return classpath;
    }

    private static void assertJsonEnvelope(String json, boolean ok) {
        assertTrue(json.startsWith("{"), json);
        assertTrue(json.endsWith("}"), json);
        assertTrue(json.contains("\"ok\":" + ok), json);
        assertTrue(json.contains("\"command\":"), json);
    }

    private static void assertJsonLines(String output) {
        for (String line : output.lines().filter(value -> !value.isBlank()).toList()) {
            assertTrue(line.startsWith("{"), line);
            assertTrue(line.endsWith("}"), line);
        }
    }

    private static PGSimpleDataSource dataSource() {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setURL(JDBC_URL);
        source.setUser(JDBC_USER);
        source.setPassword(JDBC_PASSWORD);
        return source;
    }

    private record ProcessResult(int exitCode, String stdout, String stderr) {
    }
}
