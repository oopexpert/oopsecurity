package de.oopexpert.security.adapters.outbound.postgres;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateRightCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.GrantPermissionCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfSystemProperty(named = "security.postgres.tests", matches = "true")
class PostgresSecurityIntegrationTest {

    private static final String JDBC_URL = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_URL", "jdbc:postgresql://localhost:55433/security_it");
    private static final String JDBC_USER = System.getenv().getOrDefault("SECURITY_POSTGRES_USER", "security");
    private static final String JDBC_PASSWORD = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_PASSWORD", "security-local-test");

    @BeforeEach
    void resetSchema() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }
    }

    @Test
    void persistsAndReloadsSecurityStateAcrossAssemblies() {
        SecurityConfig config = SecurityConfig.defaults()
                .withDataSource(dataSource())
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword("admin-initial");
        SecurityAssembly first = SecurityAssembly.create(config);
        first.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "admin-initial"));
        first.useCase().changeOwnPassword(new ChangeOwnPasswordCommand("admin-initial", "admin-secret"));
        UserId userId = first.useCase().createUser(new CreateUserCommand("postgres_user", "user-secret")).id();
        GroupId groupId = first.useCase().createGroup(new CreateGroupCommand("postgres_group")).id();
        first.useCase().addMember(new AddMemberCommand(groupId, SubjectId.of(userId)));
        var right = first.useCase().createRight(new CreateRightCommand("postgres_access"));
        first.useCase().setAllowedAuthorities(new de.oopexpert.security.ports.inbound.command.SetAllowedAuthoritiesCommand(
                first.rootTarget().typeId(), java.util.Set.of(right.authorityId())));
        first.useCase().grantPermission(new GrantPermissionCommand(
                SubjectId.of(userId), right.authorityId(), first.rootTarget()));

        SecurityAssembly second = SecurityAssembly.create(config.withInitialAdminPassword("ignored-initial"));
        second.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "admin-secret"));
        assertEquals("postgres_user", second.useCase().getUser(userId).orElseThrow().name());
        assertEquals("postgres_group", second.useCase().getGroup(groupId).orElseThrow().name());
        assertEquals(1, second.useCase().getGroup(groupId).orElseThrow().members().size());
        assertEquals(true, second.useCase().hasPermission(SubjectId.of(userId), right.authorityId(), second.rootTarget()));
        assertEquals(2, second.useCase().getRoles().size());
        assertEquals(new UserId(3), second.useCase().createUser(new CreateUserCommand("next_user", "next-secret")).id());
    }

    @Test
    void initializesEmptyDatabaseWithCurrentSchemaVersion() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());

        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT version FROM sec_schema_version WHERE singleton = TRUE")) {
            assertEquals(true, result.next());
            assertEquals(5, result.getInt(1));
            assertEquals(false, result.next());
        }
        assertEquals(5, countRows("sec_sequences"));
    }

    @Test
    void acceptsExistingCurrentSchema() {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());

        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
    }

    @Test
    void migratesVersionFourSchemaAndPersistsExactAllowedAuthoritySet() throws SQLException {
        PostgresSecurityStore store = new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE sec_allowed_authorities");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 4 WHERE singleton = TRUE");
        }
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        assertEquals(5, readSchemaVersion());

        var right = new de.oopexpert.security.domain.model.ids.AuthorityId(
                de.oopexpert.security.domain.model.ids.AuthorityType.RIGHT, 5);
        var role = new de.oopexpert.security.domain.model.ids.AuthorityId(
                de.oopexpert.security.domain.model.ids.AuthorityType.ROLE, 8);
        store.setAllowedAuthorities("example.Document", java.util.Set.of(right, role));

        assertEquals(java.util.Set.of(right, role), store.findAllowedAuthorities("example.Document"));
        assertEquals(java.util.Set.of(), store.findAllowedAuthorities("example.Invoice"));
        store.setAllowedAuthorities("example.Document", java.util.Set.of(role));
        assertEquals(java.util.Set.of(role), store.findAllowedAuthorities("example.Document"));
    }

    @Test
    void migratesVersionTwoSchemaToAddSessionUserIndex() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE sec_allowed_authorities");
            statement.executeUpdate("DROP INDEX sec_cli_sessions_user_id_idx");
            statement.executeUpdate("DROP TABLE sec_audit_events");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 2 WHERE singleton = TRUE");
        }

        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());

        assertEquals(5, readSchemaVersion());
        assertEquals(true, hasCliSessionUserIndex());
    }

    @Test
    void migratesVersionThreeSchemaToAddAuditEventTable() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE sec_allowed_authorities");
            statement.executeUpdate("DROP TABLE sec_audit_events");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 3 WHERE singleton = TRUE");
        }

        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());

        assertEquals(5, readSchemaVersion());
        assertEquals(true, tableExists("sec_audit_events"));
    }

    @Test
    void auditEventsAreStoredInBusinessTransactionAndIndependentFailuresSurviveRollback() throws SQLException {
        PostgresSecurityStore store = new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        var success = new de.oopexpert.security.domain.model.AuditEvent(
                100L, "alice", "USER_CREATE", "User#2", de.oopexpert.security.domain.model.AuditEvent.Outcome.SUCCESS);
        var failure = new de.oopexpert.security.domain.model.AuditEvent(
                101L, "alice", "USER_CREATE", "User#2", de.oopexpert.security.domain.model.AuditEvent.Outcome.FAILURE);

        assertThrows(IllegalStateException.class, () -> store.execute(() -> {
            store.publishAudit(success);
            store.publishAuditIndependently(failure);
            throw new IllegalStateException("business rollback");
        }));

        assertEquals(1, countAuditRows("FAILURE"));
        assertEquals(0, countAuditRows("SUCCESS"));
        store.execute(() -> store.publishAudit(success));
        assertEquals(1, countAuditRows("SUCCESS"));
    }

    @Test
    void migratesVersionOneSchemaAndPreservesExistingUser() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO sec_users VALUES (71, 'preserved', 'hash', FALSE)");
            statement.executeUpdate("DROP TABLE sec_allowed_authorities");
            statement.executeUpdate("DROP TABLE sec_audit_events");
            statement.executeUpdate("DROP INDEX sec_cli_sessions_user_id_idx");
            statement.executeUpdate("DROP TABLE sec_login_attempts");
            statement.executeUpdate("DROP TABLE sec_login_lockouts");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 1 WHERE singleton = TRUE");
        }

        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());

        assertPreservedUser();
        assertEquals(5, readSchemaVersion());
        assertEquals(15, countTablesWithPrefix("sec_"));
    }

    @Test
    void bulkRevokesAllTokensOnlyForTargetUserWithoutClearingCurrentSession() throws SQLException {
        SecurityConfig config = SecurityConfig.defaults()
                .withDataSource(dataSource())
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword("session-admin-pass");
        SecurityAssembly assembly = SecurityAssembly.create(config);
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "session-admin-pass"));
        assembly.useCase().changeOwnPassword(new ChangeOwnPasswordCommand(
                "session-admin-pass", "session-admin-new-pass"));
        UserId otherId = assembly.useCase().createUser(new CreateUserCommand("session_user", "session-user-pass")).id();
        var tokens = assembly.sessionTokens().orElseThrow();
        String firstAdminToken = tokens.issueToken(java.time.Duration.ofHours(1));
        String secondAdminToken = tokens.issueToken(java.time.Duration.ofHours(1));
        assembly.useCase().logout();
        assembly.useCase().login(new LoginCommand("session_user", "session-user-pass"));
        String otherToken = tokens.issueToken(java.time.Duration.ofHours(1));
        assembly.useCase().logout();
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "session-admin-new-pass"));
        String currentAdminToken = tokens.issueToken(java.time.Duration.ofHours(1));

        int revoked = tokens.revokeAllForUser(new UserId(1));

        assertEquals(3, revoked);
        assertEquals(currentAdminToken, tokens.currentToken().orElseThrow());
        assertEquals(SecurityDefaults.ADMIN_USERNAME, assembly.useCase().currentLogin().orElseThrow().username());
        assertEquals(1, countRows("sec_cli_sessions"));
        SecurityAssembly verifier = SecurityAssembly.create(config);
        assertEquals(true, verifier.authenticateSessionToken(otherToken));
        assertEquals(false, verifier.authenticateSessionToken(firstAdminToken));
        assertEquals(false, verifier.authenticateSessionToken(secondAdminToken));
        assertEquals(false, verifier.authenticateSessionToken(currentAdminToken));
        assertEquals(1, tokens.revokeAllForUser(otherId));
        assertEquals(0, tokens.revokeAllForUser(otherId));
    }

    @Test
    void adminUseCaseRevokesUserTokensAndRejectsUnknownUser() {
        SecurityConfig config = SecurityConfig.defaults()
                .withDataSource(dataSource())
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword("session-admin-pass");
        SecurityAssembly assembly = SecurityAssembly.create(config);
        assembly.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "session-admin-pass"));
        assembly.useCase().changeOwnPassword(new ChangeOwnPasswordCommand(
                "session-admin-pass", "session-admin-new-pass"));
        String token = assembly.sessionTokens().orElseThrow().issueToken(java.time.Duration.ofHours(1));

        var result = assembly.useCase().revokeUserCliSessions(
                new de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand(new UserId(1)));

        assertEquals(1, result.revokedCount());
        assertEquals(true, assembly.sessionTokens().orElseThrow().currentToken().isPresent());
        assertThrows(de.oopexpert.security.domain.model.exception.NotFoundException.class,
                () -> assembly.useCase().revokeUserCliSessions(
                        new de.oopexpert.security.ports.inbound.command.RevokeUserCliSessionsCommand(
                                new UserId(999))));
        assertEquals(false, assembly.authenticateSessionToken(token));
    }

    @Test
    void rollsBackFailedVersionOneMigration() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE sec_audit_events");
            statement.executeUpdate("DROP TABLE sec_allowed_authorities");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 3 WHERE singleton = TRUE");
            statement.executeUpdate("DROP INDEX sec_cli_sessions_user_id_idx");
            statement.executeUpdate("DROP TABLE sec_login_attempts");
            statement.executeUpdate("DROP TABLE sec_login_lockouts");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 1 WHERE singleton = TRUE");
            statement.executeUpdate("CREATE SEQUENCE security_login_attempt_id_seq");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertEquals(1, readSchemaVersion());
        assertEquals(false, tableExists("sec_login_attempts"));
        assertEquals(false, tableExists("sec_login_lockouts"));
    }

    @Test
    void postgresLoginLockoutIsSharedAcrossAssembliesAndResetsAfterSuccess() throws SQLException {
        SecurityConfig config = SecurityConfig.defaults()
                .withDataSource(dataSource())
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword("lockout-admin-pass")
                .withLoginFailureThreshold(2);
        SecurityAssembly first = SecurityAssembly.create(config);
        first.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "lockout-admin-pass"));
        first.useCase().changeOwnPassword(new ChangeOwnPasswordCommand(
                "lockout-admin-pass", "lockout-admin-new-pass"));
        first.useCase().logout();
        org.junit.jupiter.api.Assertions.assertThrows(de.oopexpert.security.domain.model.exception.LoginException.class,
                () -> first.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "wrong-pass")));

        SecurityAssembly second = SecurityAssembly.create(config);
        org.junit.jupiter.api.Assertions.assertThrows(de.oopexpert.security.domain.model.exception.LoginException.class,
                () -> second.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "wrong-pass")));
        org.junit.jupiter.api.Assertions.assertThrows(de.oopexpert.security.domain.model.exception.LoginException.class,
                () -> second.useCase().login(new LoginCommand(
                        SecurityDefaults.ADMIN_USERNAME, "lockout-admin-new-pass")));
        assertEquals(1, countRows("sec_login_lockouts"));
    }

    @Test
    void serializesConcurrentInitialization() throws SQLException {
        java.util.concurrent.CompletableFuture<Void> first = java.util.concurrent.CompletableFuture.runAsync(
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));
        java.util.concurrent.CompletableFuture<Void> second = java.util.concurrent.CompletableFuture.runAsync(
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        first.join();
        second.join();

        assertEquals(1, countRows("sec_schema_version"));
        assertEquals(5, countRows("sec_sequences"));
    }

    @Test
    void rejectsUnversionedExistingSchemaWithoutChangingIt() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE sec_users (id BIGINT PRIMARY KEY, name VARCHAR(30) NOT NULL, "
                    + "password_hash VARCHAR(512) NOT NULL, password_change_required BOOLEAN NOT NULL)");
            statement.executeUpdate("INSERT INTO sec_users VALUES (71, 'legacy', 'hash', FALSE)");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertEquals(1, countRows("sec_users"));
        assertEquals(0, countRows("sec_schema_version"));
    }

    @Test
    void rejectsUnsupportedSchemaVersionWithoutChangingIt() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE sec_schema_version SET version = ? WHERE singleton = TRUE")) {
            statement.setInt(1, 99);
            statement.executeUpdate();
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT version FROM sec_schema_version WHERE singleton = TRUE")) {
            assertEquals(true, result.next());
            assertEquals(99, result.getInt(1));
        }
    }

    @Test
    void rejectsPartialSchemaWithoutCreatingMissingTables() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE sec_users (id BIGINT PRIMARY KEY)");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertEquals(1, countTablesWithPrefix("sec_"));
    }

    @Test
    void rejectsSchemaWithMissingVersionRowWithoutChangingIt() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM sec_schema_version");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertEquals(0, countRows("sec_schema_version"));
        assertEquals(5, countRows("sec_sequences"));
    }

    @Test
    void rejectsWrongRequiredColumnTypeWithoutChangingTablesOrData() throws SQLException {
        createVersionOneSchemaWithUser();
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE sec_users ALTER COLUMN password_change_required TYPE INTEGER "
                    + "USING CASE WHEN password_change_required THEN 1 ELSE 0 END");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertPreservedUser();
        assertEquals("integer", columnDataType("sec_users", "password_change_required"));
        assertEquals(11, countTablesWithPrefix("sec_"));
        assertEquals(1, readSchemaVersion());
    }

    @Test
    void rejectsMissingRequiredPrimaryKeyWithoutChangingTablesOrData() throws SQLException {
        createVersionOneSchemaWithUser();
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE sec_users DROP CONSTRAINT sec_users_pkey");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertPreservedUser();
        assertEquals(false, hasConstraint("sec_users", "PRIMARY KEY"));
        assertEquals(11, countTablesWithPrefix("sec_"));
        assertEquals(1, readSchemaVersion());
    }

    @Test
    void rejectsMissingRequiredNotNullConstraintWithoutChangingTablesOrData() throws SQLException {
        createVersionOneSchemaWithUser();
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE sec_users ALTER COLUMN name DROP NOT NULL");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertPreservedUser();
        assertEquals("YES", columnNullable("sec_users", "name"));
        assertEquals(11, countTablesWithPrefix("sec_"));
        assertEquals(1, readSchemaVersion());
    }

    @Test
    void rejectsMissingSchemaVersionSingletonCheckWithoutChangingData() throws SQLException {
        createVersionOneSchemaWithUser();
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE sec_schema_version DROP CONSTRAINT sec_schema_version_singleton_check");
        }

        assertThrows(IllegalStateException.class,
                () -> new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty()));

        assertPreservedUser();
        assertEquals(false, hasSchemaVersionSingletonCheck());
        assertEquals(1, readSchemaVersion());
    }

    @Test
    void databaseRollsBackMutationsWhenUnitOfWorkFails() {
        PostgresSecurityStore store = new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        assertThrows(IllegalStateException.class, () -> store.execute(() -> {
            UserId userId = store.nextUserId();
            store.save(new User(userId.value(), "rolled_back", "hash"));
            throw new IllegalStateException("rollback");
        }));
        assertEquals(true, store.findUserById(new UserId(1)).isEmpty());
        assertEquals(1, store.nextUserId().value());
    }

    @Test
    void cliSessionTokenSurvivesProcessAssemblyAndCanBeRevoked() {
        SecurityConfig config = SecurityConfig.defaults()
                .withDataSource(dataSource())
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword("session-admin-pass");
        SecurityAssembly first = SecurityAssembly.create(config);
        first.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "session-admin-pass"));
        first.useCase().changeOwnPassword(new ChangeOwnPasswordCommand("session-admin-pass", "session-admin-new-pass"));
        String token = first.sessionTokens().orElseThrow().issueToken(java.time.Duration.ofHours(1));

        SecurityAssembly nextProcess = SecurityAssembly.create(config);
        assertEquals(true, nextProcess.authenticateSessionToken(token));
        assertEquals(SecurityDefaults.ADMIN_USERNAME,
                nextProcess.useCase().currentLogin().orElseThrow().username());
        assertEquals(2, nextProcess.useCase().getRoles().size());

        nextProcess.sessionTokens().orElseThrow().revoke(token);
        SecurityAssembly afterLogout = SecurityAssembly.create(config);
        assertEquals(false, afterLogout.authenticateSessionToken(token));
    }

    @Test
    void expiredCliSessionTokenIsRejected() throws InterruptedException {
        SecurityConfig config = SecurityConfig.defaults()
                .withDataSource(dataSource())
                .withPasswordHasher(new de.oopexpert.security.testsupport.FastPasswordHasher())
                .withInitialAdminPassword("session-admin-pass");
        SecurityAssembly first = SecurityAssembly.create(config);
        first.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "session-admin-pass"));
        String token = first.sessionTokens().orElseThrow().issueToken(java.time.Duration.ofMillis(1));
        Thread.sleep(15);

        SecurityAssembly nextProcess = SecurityAssembly.create(config);
        assertEquals(false, nextProcess.authenticateSessionToken(token));
    }

    private static PGSimpleDataSource dataSource() {
        return dataSource(JDBC_URL);
    }

    static PGSimpleDataSource dataSource(String jdbcUrl) {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setURL(jdbcUrl);
        source.setUser(JDBC_USER);
        source.setPassword(JDBC_PASSWORD);
        return source;
    }

    private static void createVersionOneSchemaWithUser() throws SQLException {
        new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE sec_audit_events");
            statement.executeUpdate("DROP TABLE sec_allowed_authorities");
            statement.executeUpdate("DROP INDEX sec_cli_sessions_user_id_idx");
            statement.executeUpdate("DROP TABLE sec_login_attempts");
            statement.executeUpdate("DROP TABLE sec_login_lockouts");
            statement.executeUpdate("UPDATE sec_schema_version SET version = 1 WHERE singleton = TRUE");
            statement.executeUpdate("INSERT INTO sec_users VALUES (71, 'preserved', 'hash', FALSE)");
        }
    }

    private static int readSchemaVersion() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT version FROM sec_schema_version WHERE singleton = TRUE")) {
            if (!result.next()) {
                return 0;
            }
            return result.getInt(1);
        }
    }

    private static void assertPreservedUser() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT id, name, password_hash, password_change_required FROM sec_users WHERE id = 71")) {
            assertEquals(true, result.next());
            assertEquals(71, result.getLong("id"));
            assertEquals("preserved", result.getString("name"));
            assertEquals("hash", result.getString("password_hash"));
            assertEquals(false, result.getBoolean("password_change_required"));
            assertEquals(false, result.next());
        }
    }

    private static String columnDataType(String table, String column) throws SQLException {
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "SELECT data_type FROM information_schema.columns WHERE table_schema = current_schema() "
                        + "AND table_name = ? AND column_name = ?")) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getString("data_type");
            }
        }
    }

    private static String columnNullable(String table, String column) throws SQLException {
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "SELECT is_nullable FROM information_schema.columns WHERE table_schema = current_schema() "
                        + "AND table_name = ? AND column_name = ?")) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getString("is_nullable");
            }
        }
    }

    private static boolean hasConstraint(String table, String constraintType) throws SQLException {
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM information_schema.table_constraints WHERE table_schema = current_schema() "
                        + "AND table_name = ? AND constraint_type = ?")) {
            statement.setString(1, table);
            statement.setString(2, constraintType);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static boolean hasSchemaVersionSingletonCheck() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT pg_get_expr(constraint_definition.conbin, constraint_definition.conrelid) "
                                + "FROM pg_constraint constraint_definition "
                                + "JOIN pg_class relation ON relation.oid = constraint_definition.conrelid "
                                + "JOIN pg_namespace namespace ON namespace.oid = relation.relnamespace "
                                + "WHERE namespace.nspname = current_schema() AND relation.relname = 'sec_schema_version' "
                                + "AND constraint_definition.contype = 'c'")) {
            while (result.next()) {
                String expression = result.getString(1).replace("(", "").replace(")", "").trim();
                if ("singleton".equals(expression)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static int countRows(String table) throws SQLException {
        if (!java.util.List.of("sec_users", "sec_sequences", "sec_schema_version", "sec_login_lockouts",
                "sec_cli_sessions", "sec_audit_events", "sec_allowed_authorities")
                .contains(table)) {
            throw new IllegalArgumentException("Unsupported test table: " + table);
        }
        try (Connection connection = dataSource().getConnection()) {
            try (PreparedStatement exists = connection.prepareStatement(
                    "SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = ?")) {
                exists.setString(1, table);
                try (ResultSet result = exists.executeQuery()) {
                    if (!result.next()) {
                        return 0;
                    }
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT COUNT(*) FROM " + table)) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    private static int countTablesWithPrefix(String prefix) throws SQLException {
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(DISTINCT table_name) FROM information_schema.columns "
                        + "WHERE table_schema = current_schema() AND left(table_name, 4) = ?")) {
            statement.setString(1, prefix);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }

    private static boolean tableExists(String table) throws SQLException {
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = ?")) {
            statement.setString(1, table);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static boolean hasCliSessionUserIndex() throws SQLException {
        try (Connection connection = dataSource().getConnection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(
                        "SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() "
                                + "AND indexname = 'sec_cli_sessions_user_id_idx'")) {
            return result.next();
        }
    }

    private static int countAuditRows(String outcome) throws SQLException {
        try (Connection connection = dataSource().getConnection(); PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM sec_audit_events WHERE outcome = ?")) {
            statement.setString(1, outcome);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }
}
