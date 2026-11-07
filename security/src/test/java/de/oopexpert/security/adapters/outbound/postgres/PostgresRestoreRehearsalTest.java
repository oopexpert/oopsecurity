package de.oopexpert.security.adapters.outbound.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.exception.LoginException;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.postgresql.ds.PGSimpleDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Explicit, destructive only to uniquely named temporary databases on the local test Compose server. */
@EnabledIfSystemProperty(named = "security.postgres.restore.rehearsal", matches = "true")
class PostgresRestoreRehearsalTest {

    private static final String JDBC_URL = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_REHEARSAL_URL", "jdbc:postgresql://localhost:55433/security_it");
    private static final String JDBC_USER = System.getenv().getOrDefault("SECURITY_POSTGRES_USER", "security");
    private static final String JDBC_PASSWORD = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_PASSWORD", "security-local-test");
    private static final String INITIAL_PASSWORD = "rehearsal-admin-initial";
    private static final String ADMIN_PASSWORD = "rehearsal-admin-changed";
    private static final String USERNAME = "rehearsal_user";
    private static final String USER_PASSWORD = "rehearsal-user-password";
    private static final String RIGHT_NAME = "REHEARSAL_READ";
    private static final String CUSTOM_FORMAT = "custom";
    private static final String CONTAINER = "security-postgres-test-v18";

    @Test
    void restoresSyntheticBackupAndInvalidatesBackedUpCliToken() throws Exception {
        ensureLocalTestServer();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String sourceDatabase = "restore_src_" + suffix;
        String restoreDatabase = "restore_dst_" + suffix;
        Path backup = Files.createTempFile("security-restore-rehearsal-", ".dump");
        boolean sourceCreated = false;
        boolean restoreCreated = false;
        Throwable cleanupFailure = null;
        try {
            createDatabase(sourceDatabase);
            sourceCreated = true;
            createDatabase(restoreDatabase);
            restoreCreated = true;

            String sourceUrl = databaseUrl(sourceDatabase);
            SecurityConfig sourceConfig = config(sourceUrl);
            SecurityAssembly source = SecurityAssembly.create(sourceConfig);
            source.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, INITIAL_PASSWORD));
            source.useCase().changeOwnPassword(new ChangeOwnPasswordCommand(INITIAL_PASSWORD, ADMIN_PASSWORD));
            var user = source.useCase().createUser(new CreateUserCommand(USERNAME, USER_PASSWORD));
            var right = source.useCase().createRight(new CreateRightCommand(RIGHT_NAME));
            source.useCase().setAllowedAuthorities(new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(
                    source.rootTarget().typeId(), java.util.Set.of(right.authorityId())));
            source.useCase().grantPermission(new GrantPermissionCommand(
                    SubjectId.of(user.id()), right.authorityId(), source.rootTarget()));
            String backedUpToken = source.sessionTokens().orElseThrow().issueToken(java.time.Duration.ofHours(1));
            assertNotNull(backedUpToken);

            String containerBackup = "/tmp/security-restore-rehearsal-" + suffix + ".dump";
            runPostgresTool("pg_dump", "--format=" + CUSTOM_FORMAT, "--no-owner", "--no-acl",
                    "--username=" + JDBC_USER, "--dbname=" + sourceDatabase, "--file=" + containerBackup);
            runDocker("cp", CONTAINER + ":" + containerBackup, backup.toAbsolutePath().toString());
            runDocker("cp", backup.toAbsolutePath().toString(), CONTAINER + ":" + containerBackup);
            runPostgresTool("pg_restore", "--no-owner", "--no-acl", "--exit-on-error",
                    "--username=" + JDBC_USER, "--dbname=" + restoreDatabase, containerBackup);

            assertEquals(5, readSchemaVersion(restoreDatabase));
            assertTrue(countRows(restoreDatabase, "sec_audit_events", null) > 0);
            assertEquals(1, countRows(restoreDatabase, "sec_users", "id = 2"));
            assertEquals(1, countRows(restoreDatabase, "sec_permissions", "subject_type = 'USER' AND subject_id = 2"));
            assertEquals(1, countRows(restoreDatabase, "sec_cli_sessions", null));

            // Revoke copied credentials before constructing an adapter or application against the restore.
            try (Connection connection = connect(restoreDatabase); Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM sec_cli_sessions");
            }
            assertEquals(0, countRows(restoreDatabase, "sec_cli_sessions", null));

            SecurityAssembly restored = SecurityAssembly.create(config(databaseUrl(restoreDatabase)));
            assertFalse(restored.authenticateSessionToken(backedUpToken));
            restored.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, ADMIN_PASSWORD));
            assertEquals(USERNAME, restored.useCase().getUser(user.id()).orElseThrow().name());
            assertTrue(restored.useCase().hasPermission(
                    SubjectId.of(user.id()), right.authorityId(), restored.rootTarget()));
            restored.useCase().logout();
            restored.useCase().login(new LoginCommand(USERNAME, USER_PASSWORD));
            assertEquals(USERNAME, restored.useCase().currentLogin().orElseThrow().username());

            System.out.println("RESTORE_REHEARSAL_OK schema=4 data=preserved login=passed backed-up-token=rejected");
        } finally {
            String containerBackup = "/tmp/security-restore-rehearsal-" + suffix + ".dump";
            try {
                runDocker("exec", CONTAINER, "rm", "-f", containerBackup);
            } catch (Exception failure) {
                System.err.println("Restore rehearsal: konnte temporaeres Container-Backup nicht entfernen.");
                cleanupFailure = appendCleanupFailure(cleanupFailure, failure);
            }
            if (restoreCreated) {
                try {
                    dropDatabase(restoreDatabase);
                } catch (Exception failure) {
                    cleanupFailure = appendCleanupFailure(cleanupFailure, failure);
                }
            }
            if (sourceCreated) {
                try {
                    dropDatabase(sourceDatabase);
                } catch (Exception failure) {
                    cleanupFailure = appendCleanupFailure(cleanupFailure, failure);
                }
            }
            try {
                Files.deleteIfExists(backup);
            } catch (Exception failure) {
                cleanupFailure = appendCleanupFailure(cleanupFailure, failure);
            }
            if (cleanupFailure != null) {
                throw new IllegalStateException("Restore rehearsal cleanup failed", cleanupFailure);
            }
        }
    }

    private static SecurityConfig config(String jdbcUrl) {
        return SecurityConfig.defaults()
                .withDataSource(PostgresSecurityIntegrationTest.dataSource(jdbcUrl))
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword(INITIAL_PASSWORD);
    }

    private static void ensureLocalTestServer() throws Exception {
        java.net.URI uri = java.net.URI.create(JDBC_URL.substring("jdbc:".length()));
        String host = uri.getHost();
        int port = uri.getPort();
        if (!"localhost".equalsIgnoreCase(host) && !"127.0.0.1".equals(host) && !"::1".equals(host)) {
            throw new IllegalStateException("Restore rehearsal accepts only localhost PostgreSQL");
        }
        if (port != 55433) {
            throw new IllegalStateException("Restore rehearsal accepts only the local test Compose port 55433");
        }
        verifyComposeContainer();
        // Verify server identity and its fixed test database before any create/drop command is possible.
        try (Connection connection = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASSWORD)) {
            String database;
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                "SELECT current_database(), inet_server_port(), version()")) {
                if (!result.next()) {
                    throw new IllegalStateException("Could not identify PostgreSQL test server");
                }
                database = result.getString(1);
                int serverPort = result.getInt(2);
                String version = result.getString(3);
                if (!"security_it".equals(database) || serverPort != 5432 || !version.startsWith("PostgreSQL 18")) {
                    throw new IllegalStateException("Connected server is not the expected local test Compose instance");
                }
            }
        }
    }

    private static void createDatabase(String database) throws Exception {
        assertOwnedDatabaseName(database);
        try (Connection connection = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASSWORD);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + database);
        }
    }

    private static void dropDatabase(String database) throws Exception {
        assertOwnedDatabaseName(database);
        try (Connection connection = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASSWORD);
                Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
        }
    }

    private static Connection connect(String database) throws Exception {
        return DriverManager.getConnection(databaseUrl(database), JDBC_USER, JDBC_PASSWORD);
    }

    private static String databaseUrl(String database) {
        return "jdbc:postgresql://localhost:55433/" + database;
    }

    private static int readSchemaVersion(String database) throws Exception {
        try (Connection connection = connect(database); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT version FROM sec_schema_version WHERE singleton = TRUE")) {
            assertTrue(result.next());
            int version = result.getInt(1);
            assertFalse(result.next());
            return version;
        }
    }

    private static int countRows(String database, String table, String where) throws Exception {
        if (!java.util.Set.of("sec_users", "sec_permissions", "sec_cli_sessions", "sec_audit_events")
                .contains(table)) {
            throw new IllegalArgumentException("Unsupported rehearsal table");
        }
        String sql = "SELECT COUNT(*) FROM " + table + (where == null ? "" : " WHERE " + where);
        try (Connection connection = connect(database); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private static void runPostgresTool(String tool, String... arguments) throws Exception {
        String[] dockerCommand = new String[arguments.length + 3];
        dockerCommand[0] = "exec";
        dockerCommand[1] = CONTAINER;
        dockerCommand[2] = tool;
        System.arraycopy(arguments, 0, dockerCommand, 3, arguments.length);
        runDocker(dockerCommand);
    }

    private static void verifyComposeContainer() throws Exception {
        ProcessResult inspection = runDockerCapture("inspect", "--format",
                "{{.Config.Image}}|{{.State.Running}}|{{json .NetworkSettings.Ports}}", CONTAINER);
        if (!inspection.output().startsWith("postgres:18-alpine|true|")
                || !inspection.output().contains("55433")) {
            throw new IllegalStateException("Expected running postgres:18-alpine test container on port 55433");
        }
    }

    private static void runDocker(String... arguments) throws Exception {
        runDockerCapture(arguments);
    }

    private static ProcessResult runDockerCapture(String... arguments) throws Exception {
        String[] command = new String[arguments.length + 1];
        command[0] = "docker";
        System.arraycopy(arguments, 0, command, 1, arguments.length);
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();
        java.util.concurrent.CompletableFuture<byte[]> outputFuture = java.util.concurrent.CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return process.getInputStream().readAllBytes();
                    } catch (java.io.IOException failure) {
                        throw new java.util.concurrent.CompletionException(failure);
                    }
                });
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IllegalStateException("Docker PostgreSQL tool timed out");
        }
        byte[] output = outputFuture.get(10, TimeUnit.SECONDS);
        if (process.exitValue() != 0) {
            // External tools may include connection details in diagnostics. Do not echo them.
            throw new IllegalStateException("Docker PostgreSQL tool failed with exit code "
                    + process.exitValue());
        }
        return new ProcessResult(new String(output, java.nio.charset.StandardCharsets.UTF_8).trim());
    }

    private record ProcessResult(String output) {
    }

    private static void assertOwnedDatabaseName(String database) {
        if (!database.matches("restore_(src|dst)_[a-f0-9]{12}")) {
            throw new IllegalArgumentException("Refusing to modify a database not created by this rehearsal");
        }
    }

    private static Throwable appendCleanupFailure(Throwable previous, Throwable failure) {
        if (previous == null) {
            return failure;
        }
        previous.addSuppressed(failure);
        return previous;
    }
}
