package de.oopexpert.security.adapters.outbound.postgres;

import de.oopexpert.security.domain.model.AbstractRight;
import de.oopexpert.security.domain.model.AbstractUser;
import de.oopexpert.security.domain.model.Group;
import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.Permission;
import de.oopexpert.security.domain.model.Right;
import de.oopexpert.security.domain.model.Role;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.exception.NotFoundException;
import de.oopexpert.security.domain.model.exception.SecuredObjectAlreadyRegisteredException;
import de.oopexpert.security.domain.model.ids.AuthorityId;
import de.oopexpert.security.domain.model.ids.AuthorityType;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.PermissionId;
import de.oopexpert.security.domain.model.ids.RightId;
import de.oopexpert.security.domain.model.ids.RoleId;
import de.oopexpert.security.domain.model.ids.SecuredObjectId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;
import de.oopexpert.security.ports.outbound.AllowedAuthoritiesPort;
import de.oopexpert.security.ports.outbound.GrantableAuthoritiesPort;
import de.oopexpert.security.application.AuditEventListener;
import de.oopexpert.security.domain.model.AuditEvent;
import de.oopexpert.security.ports.outbound.IdGeneratorPort;
import de.oopexpert.security.ports.outbound.LoginAttemptTrackerPort;
import de.oopexpert.security.ports.outbound.PermissionRepositoryPort;
import de.oopexpert.security.ports.outbound.RightRepositoryPort;
import de.oopexpert.security.ports.outbound.SecuredObjectResolverPort;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.ports.outbound.UnitOfWorkPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.Base64;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.Supplier;

/** PostgreSQL JDBC implementation of the security persistence ports. */
public final class PostgresSecurityStore implements UserRepositoryPort, RightRepositoryPort,
        PermissionRepositoryPort, SecuredObjectResolverPort, IdGeneratorPort, UnitOfWorkPort, SessionTokenPort,
        LoginAttemptTrackerPort, AllowedAuthoritiesPort, GrantableAuthoritiesPort {

    private final DataSource dataSource;
    private final BusinessObjectResolverPort businessObjects;
    private final ThreadLocal<Transaction> transaction = new ThreadLocal<>();
    private final ThreadLocal<String> currentToken = new ThreadLocal<>();
    private final SessionPort session;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Base64.Encoder TOKEN_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final int SCHEMA_VERSION = 6;
    private static final long SCHEMA_LOCK_ID = 7_328_491_105_042_101L;
    private static final Map<String, List<String>> SCHEMA_COLUMNS = Map.ofEntries(
            Map.entry("sec_schema_version", List.of("singleton", "version")),
            Map.entry("sec_users", List.of("id", "name", "password_hash", "password_change_required")),
            Map.entry("sec_groups", List.of("id", "name", "deleted")),
            Map.entry("sec_group_members", List.of("group_id", "member_type", "member_id")),
            Map.entry("sec_rights", List.of("id", "name", "deleted")),
            Map.entry("sec_roles", List.of("id", "name", "deleted")),
            Map.entry("sec_role_rights", List.of("role_id", "authority_type", "authority_id")),
            Map.entry("sec_permissions", List.of("id", "subject_type", "subject_id", "authority_type", "authority_id", "target_id", "target_type")),
            Map.entry("sec_targets", List.of("target_id", "target_type")),
            Map.entry("sec_allowed_authorities", List.of("target_type", "authority_type", "authority_id")),
            Map.entry("sec_grantable_holders", List.of("role_id", "target_type")),
            Map.entry("sec_grantable_authorities", List.of("role_id", "target_type", "authority_type", "authority_id")),
            Map.entry("sec_sequences", List.of("name", "sequence_value")),
            Map.entry("sec_cli_sessions", List.of("token_hash", "user_id", "expires_at")),
            Map.entry("sec_login_attempts", List.of("attempt_id", "user_id", "failed_at")),
            Map.entry("sec_login_lockouts", List.of("user_id", "locked_until")),
            Map.entry("sec_audit_events", List.of("event_id", "occurred_at", "principal", "action", "target", "outcome", "details")));
    private static final Map<String, Map<String, String>> SCHEMA_COLUMN_TYPES = Map.ofEntries(
            Map.entry("sec_schema_version", types("singleton", "boolean", "version", "integer")),
            Map.entry("sec_users", types("id", "bigint", "name", "character varying(30)",
                    "password_hash", "character varying(512)", "password_change_required", "boolean")),
            Map.entry("sec_groups", types("id", "bigint", "name", "character varying(30)", "deleted", "boolean")),
            Map.entry("sec_group_members", types("group_id", "bigint", "member_type", "character varying(16)",
                    "member_id", "bigint")),
            Map.entry("sec_rights", types("id", "bigint", "name", "character varying(100)", "deleted", "boolean")),
            Map.entry("sec_roles", types("id", "bigint", "name", "character varying(100)", "deleted", "boolean")),
            Map.entry("sec_role_rights", types("role_id", "bigint", "authority_type", "character varying(16)",
                    "authority_id", "bigint")),
            Map.entry("sec_permissions", types("id", "bigint", "subject_type", "character varying(16)",
                    "subject_id", "bigint", "authority_type", "character varying(16)", "authority_id", "bigint",
                    "target_id", "bigint", "target_type", "character varying(512)")),
            Map.entry("sec_targets", types("target_id", "bigint", "target_type", "character varying(512)")),
            Map.entry("sec_allowed_authorities", types("target_type", "character varying(512)",
                    "authority_type", "character varying(16)", "authority_id", "bigint")),
            Map.entry("sec_grantable_holders", types("role_id", "bigint", "target_type", "character varying(512)")),
            Map.entry("sec_grantable_authorities", types("role_id", "bigint", "target_type", "character varying(512)",
                    "authority_type", "character varying(16)", "authority_id", "bigint")),
            Map.entry("sec_sequences", types("name", "character varying(32)", "sequence_value", "bigint")),
            Map.entry("sec_cli_sessions", types("token_hash", "character(64)", "user_id", "bigint",
                    "expires_at", "bigint")),
            Map.entry("sec_login_attempts", types("attempt_id", "bigint", "user_id", "bigint", "failed_at", "bigint")),
            Map.entry("sec_login_lockouts", types("user_id", "bigint", "locked_until", "bigint")),
            Map.entry("sec_audit_events", types("event_id", "bigint", "occurred_at", "bigint",
                    "principal", "character varying(255)", "action", "character varying(100)",
                    "target", "character varying(1024)", "outcome", "character varying(16)",
                    "details", "character varying(2048)")));
    private static final Map<String, List<String>> SCHEMA_PRIMARY_KEYS = Map.ofEntries(
            Map.entry("sec_schema_version", List.of("singleton")),
            Map.entry("sec_users", List.of("id")),
            Map.entry("sec_groups", List.of("id")),
            Map.entry("sec_group_members", List.of("group_id", "member_type", "member_id")),
            Map.entry("sec_rights", List.of("id")),
            Map.entry("sec_roles", List.of("id")),
            Map.entry("sec_role_rights", List.of("role_id", "authority_type", "authority_id")),
            Map.entry("sec_permissions", List.of("id")),
            Map.entry("sec_targets", List.of("target_id", "target_type")),
            Map.entry("sec_allowed_authorities", List.of("target_type", "authority_type", "authority_id")),
            Map.entry("sec_grantable_holders", List.of("role_id", "target_type")),
            Map.entry("sec_grantable_authorities", List.of("role_id", "target_type", "authority_type", "authority_id")),
            Map.entry("sec_sequences", List.of("name")),
            Map.entry("sec_cli_sessions", List.of("token_hash")),
            Map.entry("sec_login_attempts", List.of("attempt_id")),
            Map.entry("sec_login_lockouts", List.of("user_id")),
            Map.entry("sec_audit_events", List.of("event_id")));

    public PostgresSecurityStore(DataSource dataSource, BusinessObjectResolverPort businessObjects) {
        this(dataSource, businessObjects, null, true);
    }

    public PostgresSecurityStore(
            DataSource dataSource,
            BusinessObjectResolverPort businessObjects,
            SessionPort session) {
        this(dataSource, businessObjects, session, true);
    }

    PostgresSecurityStore(
            DataSource dataSource,
            BusinessObjectResolverPort businessObjects,
            SessionPort session,
            boolean initializeSchema) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
        this.businessObjects = Objects.requireNonNull(businessObjects, "businessObjects must not be null");
        this.session = session;
        if (initializeSchema) {
            initializeSchema();
            registerPersistedSecurityTargets();
        }
    }

    public void initializeSchema() {
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                acquireSchemaLock(connection);
                Map<String, List<String>> existingTables = existingSchemaTables(connection);
                if (!existingTables.containsKey("sec_schema_version")) {
                    if (!existingTables.isEmpty()) {
                        throw new IllegalStateException(
                                "Unversioned PostgreSQL security schema found; refusing to modify existing tables");
                    }
                    createInitialSchema(connection);
                    connection.commit();
                    return;
                }
                int version = readSchemaVersion(connection);
                if (version < 1 || version > SCHEMA_VERSION) {
                    throw new IllegalStateException("Unsupported PostgreSQL security schema version: " + version
                            + " (supported: 1-" + SCHEMA_VERSION + ")");
                }
                validateSchema(connection, existingTables, version);
                while (version < SCHEMA_VERSION) {
                    migrateSchema(connection, version);
                    version++;
                    validateSchema(connection, existingSchemaTables(connection), version);
                }
                validateSchema(connection, existingSchemaTables(connection), SCHEMA_VERSION);
                connection.commit();
            } catch (RuntimeException | SQLException failure) {
                rollback(connection, failure);
                if (failure instanceof RuntimeException runtimeFailure) {
                    throw runtimeFailure;
                }
                throw databaseFailure("Could not initialize PostgreSQL security schema", (SQLException) failure);
            } finally {
                try {
                    connection.setAutoCommit(previousAutoCommit);
                } catch (SQLException ignored) {
                    // Closing the connection below releases it to its owning DataSource.
                }
            }
        } catch (SQLException failure) {
            throw databaseFailure("Could not initialize PostgreSQL security schema", failure);
        }
    }

    private static void acquireSchemaLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
            statement.setLong(1, SCHEMA_LOCK_ID);
            statement.execute();
        }
    }

    private static Map<String, List<String>> existingSchemaTables(Connection connection) throws SQLException {
        Map<String, List<String>> tables = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                "SELECT relation.relname, relation.relkind FROM pg_class relation "
                        + "JOIN pg_namespace namespace ON namespace.oid = relation.relnamespace "
                        + "WHERE namespace.nspname = current_schema() AND left(relation.relname, 4) = 'sec_' "
                        + "AND relation.relkind IN ('r', 'p', 'v', 'm', 'S')")) {
            while (result.next()) {
                if (!"r".equals(result.getString("relkind"))) {
                    if ("S".equals(result.getString("relkind"))
                            && "sec_audit_events_event_id_seq".equals(result.getString("relname"))) {
                        continue;
                    }
                    throw new IllegalStateException("Unsupported PostgreSQL security schema object "
                            + result.getString("relname") + "; refusing to modify existing objects");
                }
                tables.put(result.getString("relname"), new ArrayList<>());
            }
        }
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                "SELECT table_name, column_name FROM information_schema.columns "
                        + "WHERE table_schema = current_schema() AND left(table_name, 4) = 'sec_' "
                        + "ORDER BY table_name, ordinal_position")) {
            while (result.next()) {
                List<String> columns = tables.get(result.getString("table_name"));
                if (columns != null) {
                    columns.add(result.getString("column_name"));
                }
            }
        }
        return tables;
    }

    private static void createInitialSchema(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE sec_users (id BIGINT PRIMARY KEY, name VARCHAR(30) NOT NULL, password_hash VARCHAR(512) NOT NULL, password_change_required BOOLEAN NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_groups (id BIGINT PRIMARY KEY, name VARCHAR(30) NOT NULL, deleted BOOLEAN NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_group_members (group_id BIGINT NOT NULL, member_type VARCHAR(16) NOT NULL, member_id BIGINT NOT NULL, PRIMARY KEY (group_id, member_type, member_id))");
            statement.executeUpdate("CREATE TABLE sec_rights (id BIGINT PRIMARY KEY, name VARCHAR(100) NOT NULL, deleted BOOLEAN NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_roles (id BIGINT PRIMARY KEY, name VARCHAR(100) NOT NULL, deleted BOOLEAN NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_role_rights (role_id BIGINT NOT NULL, authority_type VARCHAR(16) NOT NULL, authority_id BIGINT NOT NULL, PRIMARY KEY (role_id, authority_type, authority_id))");
            statement.executeUpdate("CREATE TABLE sec_permissions (id BIGINT PRIMARY KEY, subject_type VARCHAR(16) NOT NULL, subject_id BIGINT NOT NULL, authority_type VARCHAR(16) NOT NULL, authority_id BIGINT NOT NULL, target_id BIGINT NOT NULL, target_type VARCHAR(512) NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_targets (target_id BIGINT NOT NULL, target_type VARCHAR(512) NOT NULL, PRIMARY KEY (target_id, target_type))");
            statement.executeUpdate("CREATE TABLE sec_allowed_authorities (target_type VARCHAR(512) NOT NULL, authority_type VARCHAR(16) NOT NULL, authority_id BIGINT NOT NULL, PRIMARY KEY (target_type, authority_type, authority_id))");
            createGrantableAuthoritiesTables(statement);
            statement.executeUpdate("CREATE TABLE sec_sequences (name VARCHAR(32) PRIMARY KEY, sequence_value BIGINT NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_cli_sessions (token_hash CHAR(64) PRIMARY KEY, user_id BIGINT NOT NULL, expires_at BIGINT NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_login_attempts (attempt_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, user_id BIGINT NOT NULL, failed_at BIGINT NOT NULL)");
            statement.executeUpdate("CREATE TABLE sec_login_lockouts (user_id BIGINT PRIMARY KEY, locked_until BIGINT NOT NULL)");
            statement.executeUpdate("CREATE INDEX sec_cli_sessions_user_id_idx ON sec_cli_sessions(user_id)");
            statement.executeUpdate("CREATE TABLE sec_audit_events (event_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, occurred_at BIGINT NOT NULL, principal VARCHAR(255) NOT NULL, action VARCHAR(100) NOT NULL, target VARCHAR(1024) NOT NULL, outcome VARCHAR(16) NOT NULL, details VARCHAR(2048) NOT NULL DEFAULT '')");
            statement.executeUpdate("CREATE TABLE sec_schema_version (singleton BOOLEAN PRIMARY KEY CHECK (singleton), version INTEGER NOT NULL)");
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER SEQUENCE sec_login_attempts_attempt_id_seq RENAME TO security_login_attempt_id_seq");
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO sec_schema_version(singleton, version) VALUES (TRUE, ?)")) {
            statement.setInt(1, SCHEMA_VERSION);
            statement.executeUpdate();
        }
        for (String sequence : List.of("user", "group", "right", "role", "permission")) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO sec_sequences(name, sequence_value) VALUES (?, 0)")) {
                statement.setString(1, sequence);
                statement.executeUpdate();
            }
        }
    }

    private static void migrateSchema(Connection connection, int fromVersion) throws SQLException {
        if (fromVersion < 1 || fromVersion > 5) {
            throw new IllegalStateException("No PostgreSQL security schema migration from version " + fromVersion);
        }
        try (Statement statement = connection.createStatement()) {
            if (fromVersion == 1) {
                statement.executeUpdate("CREATE TABLE sec_login_attempts (attempt_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, user_id BIGINT NOT NULL, failed_at BIGINT NOT NULL)");
                statement.executeUpdate("CREATE TABLE sec_login_lockouts (user_id BIGINT PRIMARY KEY, locked_until BIGINT NOT NULL)");
                statement.executeUpdate(
                        "ALTER SEQUENCE sec_login_attempts_attempt_id_seq RENAME TO security_login_attempt_id_seq");
            }
            if (fromVersion == 2) {
                statement.executeUpdate("CREATE INDEX sec_cli_sessions_user_id_idx ON sec_cli_sessions(user_id)");
            }
            if (fromVersion == 3) {
                statement.executeUpdate("CREATE TABLE sec_audit_events (event_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, occurred_at BIGINT NOT NULL, principal VARCHAR(255) NOT NULL, action VARCHAR(100) NOT NULL, target VARCHAR(1024) NOT NULL, outcome VARCHAR(16) NOT NULL)");
            }
            if (fromVersion == 4) {
                statement.executeUpdate("CREATE TABLE sec_allowed_authorities (target_type VARCHAR(512) NOT NULL, authority_type VARCHAR(16) NOT NULL, authority_id BIGINT NOT NULL, PRIMARY KEY (target_type, authority_type, authority_id))");
            }
            if (fromVersion == 5) {
                createGrantableAuthoritiesTables(statement);
                statement.executeUpdate("ALTER TABLE sec_audit_events ADD COLUMN details VARCHAR(2048) NOT NULL DEFAULT ''");
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE sec_schema_version SET version = ? WHERE singleton = TRUE")) {
            statement.setInt(1, fromVersion + 1);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Missing PostgreSQL security schema version");
            }
        }
    }

    private static void validateSchema(Connection connection, Map<String, List<String>> existingTables, int version)
            throws SQLException {
        Map<String, List<String>> expectedColumns = schemaColumns(version);
        Map<String, Map<String, String>> expectedTypes = schemaColumnTypes(version);
        Map<String, List<String>> expectedPrimaryKeys = schemaPrimaryKeys(version);
        if (existingTables.keySet().stream().anyMatch(table -> !expectedColumns.containsKey(table))) {
            throw new IllegalStateException("Unknown PostgreSQL security schema objects found; refusing to modify them");
        }
        if (!existingTables.keySet().containsAll(expectedColumns.keySet().stream()
                .filter(table -> !"sec_schema_version".equals(table)).toList())) {
            throw new IllegalStateException("Incomplete PostgreSQL security schema; refusing to modify existing tables");
        }
        for (Map.Entry<String, List<String>> expected : expectedColumns.entrySet()) {
            List<String> columns = existingTables.get(expected.getKey());
            if (columns == null || columns.size() != expected.getValue().size()
                    || !columns.containsAll(expected.getValue())) {
                throw new IllegalStateException("Invalid PostgreSQL security schema table " + expected.getKey()
                            + "; refusing to modify existing tables");
            }
        }
        validateColumnDefinitions(connection, expectedTypes);
        validatePrimaryKeys(connection, expectedPrimaryKeys);
        validateSchemaVersionCheck(connection);
        validateLoginSessionUserIndex(connection, version);
        readSchemaVersion(connection);
    }

    private static Map<String, List<String>> schemaColumns(int version) {
        Map<String, List<String>> columns = version < 2
                ? withoutLoginAttemptTables(SCHEMA_COLUMNS)
                : SCHEMA_COLUMNS;
        Map<String, List<String>> schema = version < 4 ? withoutAuditTable(columns) : columns;
        Map<String, List<String>> allowedSchema = version < 5 ? withoutAllowedAuthoritiesTable(schema) : schema;
        Map<String, List<String>> grantableSchema = version < 6
                ? withoutGrantableAuthoritiesTables(allowedSchema)
                : allowedSchema;
        return version < 6 ? withoutAuditDetailsColumn(grantableSchema) : grantableSchema;
    }

    private static Map<String, Map<String, String>> schemaColumnTypes(int version) {
        Map<String, Map<String, String>> types = version < 2
                ? withoutLoginAttemptTables(SCHEMA_COLUMN_TYPES)
                : SCHEMA_COLUMN_TYPES;
        Map<String, Map<String, String>> schema = version < 4 ? withoutAuditTable(types) : types;
        Map<String, Map<String, String>> allowedSchema = version < 5 ? withoutAllowedAuthoritiesTable(schema) : schema;
        Map<String, Map<String, String>> grantableSchema = version < 6
                ? withoutGrantableAuthoritiesTables(allowedSchema)
                : allowedSchema;
        return version < 6 ? withoutAuditDetailsTypes(grantableSchema) : grantableSchema;
    }

    private static Map<String, List<String>> schemaPrimaryKeys(int version) {
        Map<String, List<String>> keys = version < 2
                ? withoutLoginAttemptTables(SCHEMA_PRIMARY_KEYS)
                : SCHEMA_PRIMARY_KEYS;
        Map<String, List<String>> schema = version < 4 ? withoutAuditTable(keys) : keys;
        Map<String, List<String>> allowedSchema = version < 5 ? withoutAllowedAuthoritiesTable(schema) : schema;
        return version < 6 ? withoutGrantableAuthoritiesTables(allowedSchema) : allowedSchema;
    }

    private static <T> Map<String, T> withoutLoginAttemptTables(Map<String, T> source) {
        Map<String, T> result = new LinkedHashMap<>(source);
        result.remove("sec_login_attempts");
        result.remove("sec_login_lockouts");
        if (result.containsKey("sec_audit_events")) {
            result.remove("sec_audit_events");
        }
        return result;
    }

    private static <T> Map<String, T> withoutAuditTable(Map<String, T> source) {
        Map<String, T> result = new LinkedHashMap<>(source);
        result.remove("sec_audit_events");
        return result;
    }

    private static <T> Map<String, T> withoutAllowedAuthoritiesTable(Map<String, T> source) {
        Map<String, T> result = new LinkedHashMap<>(source);
        result.remove("sec_allowed_authorities");
        return result;
    }

    private static <T> Map<String, T> withoutGrantableAuthoritiesTables(Map<String, T> source) {
        Map<String, T> result = new LinkedHashMap<>(source);
        result.remove("sec_grantable_holders");
        result.remove("sec_grantable_authorities");
        return result;
    }

    private static Map<String, List<String>> withoutAuditDetailsColumn(Map<String, List<String>> source) {
        Map<String, List<String>> result = new LinkedHashMap<>(source);
        List<String> auditColumns = result.get("sec_audit_events");
        if (auditColumns != null) {
            result.put("sec_audit_events", auditColumns.stream().filter(column -> !"details".equals(column)).toList());
        }
        return result;
    }

    private static Map<String, Map<String, String>> withoutAuditDetailsTypes(
            Map<String, Map<String, String>> source) {
        Map<String, Map<String, String>> result = new LinkedHashMap<>(source);
        Map<String, String> auditTypes = result.get("sec_audit_events");
        if (auditTypes != null) {
            Map<String, String> columns = new LinkedHashMap<>(auditTypes);
            columns.remove("details");
            result.put("sec_audit_events", Map.copyOf(columns));
        }
        return result;
    }

    private static void createGrantableAuthoritiesTables(Statement statement) throws SQLException {
        statement.executeUpdate("CREATE TABLE sec_grantable_holders (role_id BIGINT NOT NULL, target_type VARCHAR(512) NOT NULL, PRIMARY KEY (role_id, target_type))");
        statement.executeUpdate("CREATE TABLE sec_grantable_authorities (role_id BIGINT NOT NULL, target_type VARCHAR(512) NOT NULL, authority_type VARCHAR(16) NOT NULL, authority_id BIGINT NOT NULL, PRIMARY KEY (role_id, target_type, authority_type, authority_id), FOREIGN KEY (role_id, target_type) REFERENCES sec_grantable_holders(role_id, target_type) ON DELETE CASCADE)");
    }

    private static void validateColumnDefinitions(
            Connection connection, Map<String, Map<String, String>> expectedSchemaTypes) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                "SELECT table_name, column_name, data_type, character_maximum_length, is_nullable "
                        + "FROM information_schema.columns WHERE table_schema = current_schema() "
                        + "AND left(table_name, 4) = 'sec_'")) {
            while (result.next()) {
                String table = result.getString("table_name");
                String column = result.getString("column_name");
                Map<String, String> expectedTypes = expectedSchemaTypes.get(table);
                String expectedType = expectedTypes == null ? null : expectedTypes.get(column);
                String actualType = result.getString("data_type");
                int length = result.getInt("character_maximum_length");
                if (length > 0) {
                    actualType += "(" + length + ")";
                }
                if (!Objects.equals(expectedType, actualType) || "YES".equals(result.getString("is_nullable"))) {
                    throw new IllegalStateException("Invalid PostgreSQL security schema column "
                            + table + "." + column + "; refusing to modify existing tables");
                }
            }
        }
    }

    private static void validatePrimaryKeys(
            Connection connection, Map<String, List<String>> expectedPrimaryKeys) throws SQLException {
        Map<String, List<String>> primaryKeys = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                "SELECT constraints.table_name, key_columns.column_name FROM information_schema.table_constraints constraints "
                        + "JOIN information_schema.key_column_usage key_columns "
                        + "ON key_columns.constraint_catalog = constraints.constraint_catalog "
                        + "AND key_columns.constraint_schema = constraints.constraint_schema "
                        + "AND key_columns.constraint_name = constraints.constraint_name "
                        + "AND key_columns.table_schema = constraints.table_schema "
                        + "AND key_columns.table_name = constraints.table_name "
                        + "WHERE constraints.table_schema = current_schema() "
                        + "AND constraints.constraint_type = 'PRIMARY KEY' AND left(constraints.table_name, 4) = 'sec_' "
                        + "ORDER BY constraints.table_name, key_columns.ordinal_position")) {
            while (result.next()) {
                primaryKeys.computeIfAbsent(result.getString("table_name"), ignored -> new ArrayList<>())
                        .add(result.getString("column_name"));
            }
        }
        if (!expectedPrimaryKeys.equals(primaryKeys)) {
            throw new IllegalStateException("Invalid PostgreSQL security schema primary keys; refusing to modify existing tables");
        }
    }

    private static void validateSchemaVersionCheck(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pg_get_expr(constraint_definition.conbin, constraint_definition.conrelid) AS expression "
                        + "FROM pg_constraint constraint_definition "
                        + "JOIN pg_class relation ON relation.oid = constraint_definition.conrelid "
                        + "JOIN pg_namespace namespace ON namespace.oid = relation.relnamespace "
                        + "WHERE namespace.nspname = current_schema() AND relation.relname = 'sec_schema_version' "
                        + "AND constraint_definition.contype = 'c'")) {
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String expression = result.getString("expression").replace("(", "").replace(")", "").trim();
                    if ("singleton".equals(expression)) {
                        return;
                    }
                }
            }
        }
        throw new IllegalStateException("Missing PostgreSQL security schema singleton check; refusing to modify existing tables");
    }

    private static void validateLoginSessionUserIndex(Connection connection, int version) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() "
                        + "AND tablename = 'sec_cli_sessions' AND indexname = 'sec_cli_sessions_user_id_idx' "
                        + "AND indexdef LIKE '%(user_id)%'")) {
            try (ResultSet result = statement.executeQuery()) {
                boolean exists = result.next();
                if (version >= 3 && !exists || version < 3 && exists) {
                    throw new IllegalStateException("Invalid PostgreSQL CLI session user index for schema version "
                            + version);
                }
            }
        }
    }

    private static Map<String, String> types(String... entries) {
        if (entries.length % 2 != 0) {
            throw new IllegalArgumentException("Schema types must be supplied as column/type pairs");
        }
        Map<String, String> types = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            types.put(entries[index], entries[index + 1]);
        }
        return Map.copyOf(types);
    }

    private static int readSchemaVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT version FROM sec_schema_version WHERE singleton = TRUE")) {
            if (!result.next()) {
                throw new IllegalStateException("Missing PostgreSQL security schema version");
            }
            int version = result.getInt(1);
            if (result.next()) {
                throw new IllegalStateException("Multiple PostgreSQL security schema versions found");
            }
            return version;
        }
    }

    private void registerPersistedSecurityTargets() {
        SecuritySystem system = new SecuritySystem();
        if (!isRegistered(system.securedObjectId())) {
            register(system);
        }
        for (Group group : findAllGroups()) {
            if (!isRegistered(group.securedObjectId())) {
                register(group);
            }
        }
    }

    @Override
    public <T> T execute(Supplier<T> work) {
        Objects.requireNonNull(work, "work must not be null");
        Transaction current = transaction.get();
        if (current != null) {
            current.depth++;
            try {
                return work.get();
            } catch (RuntimeException | Error failure) {
                current.rollbackOnly = true;
                throw failure;
            } finally {
                current.depth--;
            }
        }
        T result = null;
        Throwable failure = null;
        Transaction outer = null;
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            outer = new Transaction(connection);
            transaction.set(outer);
            try {
                result = work.get();
                if (outer.rollbackOnly) {
                    throw new IllegalStateException("JDBC transaction was marked rollback-only");
                }
                connection.commit();
            } catch (SQLException transactionFailure) {
                rollback(connection, transactionFailure);
                throw transactionFailure;
            } catch (RuntimeException | Error operationFailure) {
                rollback(connection, operationFailure);
                throw operationFailure;
            } finally {
                transaction.remove();
                try {
                    connection.setAutoCommit(previousAutoCommit);
                } catch (SQLException ignored) {
                    // Closing the connection below releases it to its owning DataSource.
                }
            }
        } catch (RuntimeException | Error operationFailure) {
            failure = operationFailure;
        } catch (SQLException connectionFailure) {
            failure = databaseFailure("Could not execute JDBC transaction", connectionFailure);
        }
        if (outer != null) {
            try {
                flushIndependentAuditEvents(outer);
            } catch (RuntimeException | Error auditFailure) {
                if (failure == null) {
                    failure = auditFailure;
                } else {
                    failure.addSuppressed(auditFailure);
                }
            }
        }
        if (failure instanceof RuntimeException runtimeFailure) {
            throw runtimeFailure;
        }
        if (failure instanceof Error errorFailure) {
            throw errorFailure;
        }
        return result;
    }

    @Override
    public boolean isActive() {
        return transaction.get() != null;
    }

    @Override
    public void publishAudit(AuditEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        if (transaction.get() == null) {
            throw new IllegalStateException("Transactional audit event requires an active JDBC transaction");
        }
        writeAuditEvent(event);
    }

    @Override
    public void publishAuditIndependently(AuditEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        Transaction current = transaction.get();
        if (current != null) {
            current.independentAuditEvents.add(event);
            return;
        }
        persistIndependentAuditEvent(event);
    }

    private void flushIndependentAuditEvents(Transaction completedTransaction) {
        RuntimeException failure = null;
        for (AuditEvent event : completedTransaction.independentAuditEvents) {
            try {
                persistIndependentAuditEvent(event);
            } catch (RuntimeException auditFailure) {
                if (failure == null) {
                    failure = auditFailure;
                } else {
                    failure.addSuppressed(auditFailure);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    private void persistIndependentAuditEvent(AuditEvent event) {
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                insertAuditEvent(connection, event);
                connection.commit();
            } catch (SQLException | RuntimeException | Error failure) {
                rollback(connection, failure);
                if (failure instanceof SQLException sqlFailure) {
                    throw databaseFailure("Could not persist independent audit event", sqlFailure);
                }
                throw failure;
            } finally {
                try {
                    connection.setAutoCommit(previousAutoCommit);
                } catch (SQLException ignored) {
                    // Closing the connection below releases it to its owning DataSource.
                }
            }
        } catch (SQLException failure) {
            throw databaseFailure("Could not persist independent audit event", failure);
        }
    }

    private void writeAuditEvent(AuditEvent event) {
        withConnection(connection -> {
            insertAuditEvent(connection, event);
            return null;
        });
    }

    private static void insertAuditEvent(Connection connection, AuditEvent event) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO sec_audit_events(occurred_at, principal, action, target, outcome, details) VALUES (?, ?, ?, ?, ?, ?)")) {
            statement.setLong(1, event.timestamp());
            statement.setString(2, bounded(Objects.requireNonNullElse(event.principal(), "-"), 255));
            statement.setString(3, bounded(event.action(), 100));
            statement.setString(4, bounded(Objects.requireNonNullElse(event.target(), "-"), 1024));
            statement.setString(5, event.outcome().name());
            statement.setString(6, bounded(event.details(), 2048));
            statement.executeUpdate();
        }
    }

    private static String bounded(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    @Override
    public Optional<AbstractUser> findById(SubjectId subjectId) {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        Graph graph = loadGraph();
        return Optional.ofNullable(subjectId.isUser()
                ? graph.users.get(subjectId.value())
                : graph.groups.get(subjectId.value())).filter(subject -> !(subject instanceof Group group) || !group.isDeleted());
    }

    @Override
    public Optional<User> findUserById(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return Optional.ofNullable(loadGraph().users.get(userId.value()));
    }

    @Override
    public Optional<Group> findGroupById(GroupId groupId) {
        Objects.requireNonNull(groupId, "groupId must not be null");
        return Optional.ofNullable(loadGraph().groups.get(groupId.value())).filter(group -> !group.isDeleted());
    }

    @Override
    public Optional<User> findUserByUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        return loadGraph().users.values().stream().filter(user -> user.getName().equals(username)).findFirst();
    }

    @Override
    public Optional<Group> findGroupByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return loadGraph().groups.values().stream()
                .filter(group -> !group.isDeleted() && group.getName().equals(name)).findFirst();
    }

    @Override
    public List<User> findAllUsers() {
        return new ArrayList<>(loadGraph().users.values());
    }

    @Override
    public List<Group> findAllGroups() {
        return loadGraph().groups.values().stream().filter(group -> !group.isDeleted()).toList();
    }

    @Override
    public void save(AbstractUser subject) {
        Objects.requireNonNull(subject, "subject must not be null");
        if (subject instanceof User user) {
            if (exists("sec_users", user.getId())) {
                update("UPDATE sec_users SET name = ?, password_hash = ?, password_change_required = ? WHERE id = ?",
                        statement -> {
                            statement.setString(1, user.getName());
                            statement.setString(2, user.getPasswordHash());
                            statement.setBoolean(3, user.isPasswordChangeRequired());
                            statement.setLong(4, user.getId());
                        });
            } else {
                update("INSERT INTO sec_users(id, name, password_hash, password_change_required) VALUES (?, ?, ?, ?)",
                        statement -> {
                            statement.setLong(1, user.getId());
                            statement.setString(2, user.getName());
                            statement.setString(3, user.getPasswordHash());
                            statement.setBoolean(4, user.isPasswordChangeRequired());
                        });
            }
            return;
        }
        if (subject instanceof Group group) {
            if (exists("sec_groups", group.getId())) {
                update("UPDATE sec_groups SET name = ?, deleted = ? WHERE id = ?", statement -> {
                    statement.setString(1, group.getName());
                    statement.setBoolean(2, group.isDeleted());
                    statement.setLong(3, group.getId());
                });
            } else {
                update("INSERT INTO sec_groups(id, name, deleted) VALUES (?, ?, ?)", statement -> {
                    statement.setLong(1, group.getId());
                    statement.setString(2, group.getName());
                    statement.setBoolean(3, group.isDeleted());
                });
            }
            update("DELETE FROM sec_group_members WHERE group_id = ?", statement -> statement.setLong(1, group.getId()));
            for (AbstractUser member : group.getMembers()) {
                update("INSERT INTO sec_group_members(group_id, member_type, member_id) VALUES (?, ?, ?)", statement -> {
                    statement.setLong(1, group.getId());
                    statement.setString(2, member instanceof Group ? "GROUP" : "USER");
                    statement.setLong(3, member.getId());
                });
            }
            return;
        }
        throw new IllegalArgumentException("Unsupported subject type: " + subject.getClass());
    }

    @Override
    public void delete(AbstractUser subject) {
        Objects.requireNonNull(subject, "subject must not be null");
        String table = subject instanceof User ? "sec_users" : subject instanceof Group ? "sec_groups" : null;
        if (table == null) {
            throw new IllegalArgumentException("Unsupported subject type: " + subject.getClass());
        }
        if (subject instanceof Group group) {
            update("DELETE FROM sec_group_members WHERE group_id = ?", statement -> statement.setLong(1, group.getId()));
        }
        update("DELETE FROM " + table + " WHERE id = ?", statement -> statement.setLong(1, subject.getId()));
    }

    @Override
    public Optional<AbstractRight> findById(AuthorityId authorityId) {
        Objects.requireNonNull(authorityId, "authorityId must not be null");
        Graph graph = loadGraph();
        AbstractRight right = authorityId.isRight()
                ? graph.rights.get(authorityId.value()) : graph.roles.get(authorityId.value());
        return Optional.ofNullable(right).filter(authority -> !authority.isDeleted());
    }

    @Override
    public Optional<Right> findRightById(RightId rightId) {
        Objects.requireNonNull(rightId, "rightId must not be null");
        return Optional.ofNullable(loadGraph().rights.get(rightId.value())).filter(right -> !right.isDeleted());
    }

    @Override
    public Optional<Role> findRoleById(RoleId roleId) {
        Objects.requireNonNull(roleId, "roleId must not be null");
        return Optional.ofNullable(loadGraph().roles.get(roleId.value())).filter(role -> !role.isDeleted());
    }

    @Override
    public Optional<Right> findRightByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return loadGraph().rights.values().stream().filter(right -> !right.isDeleted() && right.getName().equals(name)).findFirst();
    }

    @Override
    public Optional<Role> findRoleByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return loadGraph().roles.values().stream().filter(role -> !role.isDeleted() && role.getName().equals(name)).findFirst();
    }

    @Override
    public List<Right> findAllRights() {
        return loadGraph().rights.values().stream().filter(right -> !right.isDeleted()).toList();
    }

    @Override
    public List<Role> findAllRoles() {
        return loadGraph().roles.values().stream().filter(role -> !role.isDeleted()).toList();
    }

    @Override
    public void save(AbstractRight authority) {
        Objects.requireNonNull(authority, "authority must not be null");
        if (authority instanceof Right right) {
            saveRight(right);
            return;
        }
        if (authority instanceof Role role) {
            if (exists("sec_roles", role.getId())) {
                update("UPDATE sec_roles SET name = ?, deleted = ? WHERE id = ?", statement -> {
                    statement.setString(1, role.getName());
                    statement.setBoolean(2, role.isDeleted());
                    statement.setLong(3, role.getId());
                });
            } else {
                update("INSERT INTO sec_roles(id, name, deleted) VALUES (?, ?, ?)", statement -> {
                    statement.setLong(1, role.getId());
                    statement.setString(2, role.getName());
                    statement.setBoolean(3, role.isDeleted());
                });
            }
            update("DELETE FROM sec_role_rights WHERE role_id = ?", statement -> statement.setLong(1, role.getId()));
            for (AbstractRight child : role.getContainedRights()) {
                update("INSERT INTO sec_role_rights(role_id, authority_type, authority_id) VALUES (?, ?, ?)", statement -> {
                    statement.setLong(1, role.getId());
                    statement.setString(2, child instanceof Role ? "ROLE" : "RIGHT");
                    statement.setLong(3, child.getId());
                });
            }
            return;
        }
        throw new IllegalArgumentException("Unsupported authority type: " + authority.getClass());
    }

    private void saveRight(Right right) {
        if (exists("sec_rights", right.getId())) {
            update("UPDATE sec_rights SET name = ?, deleted = ? WHERE id = ?", statement -> {
                statement.setString(1, right.getName());
                statement.setBoolean(2, right.isDeleted());
                statement.setLong(3, right.getId());
            });
        } else {
            update("INSERT INTO sec_rights(id, name, deleted) VALUES (?, ?, ?)", statement -> {
                statement.setLong(1, right.getId());
                statement.setString(2, right.getName());
                statement.setBoolean(3, right.isDeleted());
            });
        }
    }

    @Override
    public void delete(AbstractRight authority) {
        Objects.requireNonNull(authority, "authority must not be null");
        String table = authority instanceof Right ? "sec_rights" : authority instanceof Role ? "sec_roles" : null;
        if (table == null) {
            throw new IllegalArgumentException("Unsupported authority type: " + authority.getClass());
        }
        if (authority instanceof Role role) {
            update("DELETE FROM sec_role_rights WHERE role_id = ?", statement -> statement.setLong(1, role.getId()));
        }
        update("DELETE FROM " + table + " WHERE id = ?", statement -> statement.setLong(1, authority.getId()));
    }

    @Override
    public Optional<Permission> findById(PermissionId permissionId) {
        Objects.requireNonNull(permissionId, "permissionId must not be null");
        return findPermissions(" WHERE id = ?", statement -> statement.setLong(1, permissionId.value())).stream().findFirst();
    }

    @Override
    public Optional<Permission> findByTriple(AbstractUser subject, AbstractRight authority, SecuredObjectId target) {
        Objects.requireNonNull(subject, "subject must not be null");
        Objects.requireNonNull(authority, "authority must not be null");
        Objects.requireNonNull(target, "target must not be null");
        return findPermissions(" WHERE subject_type = ? AND subject_id = ? AND authority_type = ? AND authority_id = ? AND target_id = ? AND target_type = ?",
                statement -> bindPermissionTriple(statement, subject, authority, target)).stream().findFirst();
    }

    @Override
    public List<Permission> findBySubject(AbstractUser subject) {
        Objects.requireNonNull(subject, "subject must not be null");
        return findPermissions(" WHERE subject_type = ? AND subject_id = ?", statement -> {
            statement.setString(1, subject instanceof Group ? "GROUP" : "USER");
            statement.setLong(2, subject.getId());
        });
    }

    @Override
    public List<Permission> findAll() {
        return findPermissions("", statement -> { });
    }

    @Override
    public Set<AuthorityId> findAllowedAuthorities(String typeId) {
        Objects.requireNonNull(typeId, "typeId must not be null");
        return withConnection(connection -> {
            Set<AuthorityId> result = new java.util.LinkedHashSet<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT authority_type, authority_id FROM sec_allowed_authorities WHERE target_type = ?")) {
                statement.setString(1, typeId);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        AuthorityType type = AuthorityType.valueOf(rows.getString("authority_type"));
                        result.add(new AuthorityId(type, rows.getLong("authority_id")));
                    }
                }
            }
            return Set.copyOf(result);
        });
    }

    @Override
    public void setAllowedAuthorities(String typeId, Set<AuthorityId> authorityIds) {
        Objects.requireNonNull(typeId, "typeId must not be null");
        Set<AuthorityId> exactAuthorities = Set.copyOf(authorityIds);
        withConnection(connection -> {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM sec_allowed_authorities WHERE target_type = ?")) {
                delete.setString(1, typeId);
                delete.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO sec_allowed_authorities(target_type, authority_type, authority_id) VALUES (?, ?, ?)")) {
                for (AuthorityId authorityId : exactAuthorities) {
                    insert.setString(1, typeId);
                    insert.setString(2, authorityId.type().name());
                    insert.setLong(3, authorityId.value());
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            return null;
        });
    }

    @Override
    public Map<RoleId, Set<AuthorityId>> findGrantableAuthorities(String typeId) {
        Objects.requireNonNull(typeId, "typeId must not be null");
        return withConnection(connection -> {
            Map<RoleId, Set<AuthorityId>> result = new LinkedHashMap<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT holders.role_id, authorities.authority_type, authorities.authority_id "
                            + "FROM sec_grantable_holders holders LEFT JOIN sec_grantable_authorities authorities "
                            + "ON authorities.role_id = holders.role_id AND authorities.target_type = holders.target_type "
                            + "WHERE holders.target_type = ? ORDER BY holders.role_id, authorities.authority_type, authorities.authority_id")) {
                statement.setString(1, typeId);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        RoleId holderId = new RoleId(rows.getLong("role_id"));
                        Set<AuthorityId> authorities = result.computeIfAbsent(holderId, ignored -> new java.util.LinkedHashSet<>());
                        String authorityType = rows.getString("authority_type");
                        if (authorityType != null) {
                            authorities.add(new AuthorityId(AuthorityType.valueOf(authorityType),
                                    rows.getLong("authority_id")));
                        }
                    }
                }
            }
            Map<RoleId, Set<AuthorityId>> immutable = new LinkedHashMap<>();
            result.forEach((holder, authorities) -> immutable.put(holder, Set.copyOf(authorities)));
            return Map.copyOf(immutable);
        });
    }

    @Override
    public void setGrantableAuthorities(RoleId holderRoleId, String typeId, Set<AuthorityId> authorityIds) {
        Objects.requireNonNull(holderRoleId, "holderRoleId must not be null");
        Objects.requireNonNull(typeId, "typeId must not be null");
        Set<AuthorityId> exactAuthorities = Set.copyOf(authorityIds);
        execute(() -> {
            withConnection(connection -> {
                try (PreparedStatement upsert = connection.prepareStatement(
                        "INSERT INTO sec_grantable_holders(role_id, target_type) VALUES (?, ?) "
                                + "ON CONFLICT (role_id, target_type) DO NOTHING")) {
                    upsert.setLong(1, holderRoleId.value());
                    upsert.setString(2, typeId);
                    upsert.executeUpdate();
                }
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM sec_grantable_authorities WHERE role_id = ? AND target_type = ?")) {
                    delete.setLong(1, holderRoleId.value());
                    delete.setString(2, typeId);
                    delete.executeUpdate();
                }
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO sec_grantable_authorities(role_id, target_type, authority_type, authority_id) "
                                + "VALUES (?, ?, ?, ?)")) {
                    for (AuthorityId authorityId : exactAuthorities) {
                        insert.setLong(1, holderRoleId.value());
                        insert.setString(2, typeId);
                        insert.setString(3, authorityId.type().name());
                        insert.setLong(4, authorityId.value());
                        insert.addBatch();
                    }
                    insert.executeBatch();
                }
                return null;
            });
            return null;
        });
    }

    @Override
    public void clearGrantableAuthorities(RoleId holderRoleId, String typeId) {
        Objects.requireNonNull(holderRoleId, "holderRoleId must not be null");
        Objects.requireNonNull(typeId, "typeId must not be null");
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM sec_grantable_holders WHERE role_id = ? AND target_type = ?")) {
                statement.setLong(1, holderRoleId.value());
                statement.setString(2, typeId);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public Permission save(Permission permission) {
        Objects.requireNonNull(permission, "permission must not be null");
        Binder values = statement -> {
            statement.setString(1, permission.getSubject() instanceof Group ? "GROUP" : "USER");
            statement.setLong(2, permission.getSubject().getId());
            statement.setString(3, permission.getAuthority() instanceof Role ? "ROLE" : "RIGHT");
            statement.setLong(4, permission.getAuthority().getId());
            statement.setLong(5, permission.getTarget().id());
            statement.setString(6, permission.getTarget().typeId());
        };
        if (exists("sec_permissions", permission.getId().value())) {
            update("UPDATE sec_permissions SET subject_type = ?, subject_id = ?, authority_type = ?, authority_id = ?, target_id = ?, target_type = ? WHERE id = ?",
                    statement -> {
                        values.bind(statement);
                        statement.setLong(7, permission.getId().value());
                    });
        } else {
            update("INSERT INTO sec_permissions(id, subject_type, subject_id, authority_type, authority_id, target_id, target_type) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    statement -> {
                        statement.setLong(1, permission.getId().value());
                        statement.setString(2, permission.getSubject() instanceof Group ? "GROUP" : "USER");
                        statement.setLong(3, permission.getSubject().getId());
                        statement.setString(4, permission.getAuthority() instanceof Role ? "ROLE" : "RIGHT");
                        statement.setLong(5, permission.getAuthority().getId());
                        statement.setLong(6, permission.getTarget().id());
                        statement.setString(7, permission.getTarget().typeId());
                    });
        }
        return permission;
    }

    @Override
    public void delete(Permission permission) {
        Objects.requireNonNull(permission, "permission must not be null");
        update("DELETE FROM sec_permissions WHERE id = ?", statement -> statement.setLong(1, permission.getId().value()));
    }

    @Override
    public Optional<SecuredObject> resolve(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        if (!isRegistered(securedObjectId)) {
            return Optional.empty();
        }
        if (securedObjectId.typeId().equals(SecuritySystem.class.getName())) {
            return Optional.of(new SecuritySystem(securedObjectId.id()));
        }
        if (securedObjectId.typeId().equals(Group.class.getName())) {
            return findGroupById(new GroupId(securedObjectId.id())).map(group -> group);
        }
        return businessObjects.resolve(securedObjectId)
                .filter(object -> SecuredObjectId.of(object).equals(securedObjectId));
    }

    @Override
    public void register(SecuredObject securedObject) {
        Objects.requireNonNull(securedObject, "securedObject must not be null");
        SecuredObjectId id = SecuredObjectId.of(securedObject);
        if (id.typeId().equals(Group.class.getName())) {
            // Group is stored as a security-owned target in the same repository.
        } else if (!id.typeId().equals(SecuritySystem.class.getName())) {
            businessObjects.resolve(id)
                    .filter(object -> SecuredObjectId.of(object).equals(id))
                    .orElseThrow(() -> new NotFoundException("BusinessObject", id));
        }
        try {
            update("INSERT INTO sec_targets(target_id, target_type) VALUES (?, ?)", statement -> {
                statement.setLong(1, id.id());
                statement.setString(2, id.typeId());
            });
        } catch (IllegalStateException failure) {
            SQLException sqlFailure = findSqlException(failure);
            if (sqlFailure != null
                    && sqlFailure.getSQLState() != null
                    && sqlFailure.getSQLState().startsWith("23")) {
                throw new SecuredObjectAlreadyRegisteredException(id);
            }
            throw failure;
        }
    }

    @Override
    public void unregister(SecuredObjectId securedObjectId) {
        Objects.requireNonNull(securedObjectId, "securedObjectId must not be null");
        update("DELETE FROM sec_targets WHERE target_id = ? AND target_type = ?", statement -> {
            statement.setLong(1, securedObjectId.id());
            statement.setString(2, securedObjectId.typeId());
        });
    }

    @Override
    public String issueToken(Duration lifetime) {
        Objects.requireNonNull(lifetime, "lifetime must not be null");
        if (lifetime.isZero() || lifetime.isNegative()) {
            throw new IllegalArgumentException("lifetime must be positive");
        }
        if (session == null || session.get().isEmpty()) {
            throw new IllegalStateException("A logged-in user is required to issue a session token");
        }
        byte[] random = new byte[32];
        SECURE_RANDOM.nextBytes(random);
        String token = TOKEN_ENCODER.encodeToString(random);
        String tokenHash = hashToken(token);
        LoginSession login = session.get().orElseThrow();
        long expiresAt = Math.addExact(System.currentTimeMillis(), lifetime.toMillis());
        update("INSERT INTO sec_cli_sessions(token_hash, user_id, expires_at) VALUES (?, ?, ?)", statement -> {
            statement.setString(1, tokenHash);
            statement.setLong(2, login.userId().value());
            statement.setLong(3, expiresAt);
        });
        currentToken.set(token);
        return token;
    }

    @Override
    public boolean authenticate(String token) {
        if (token == null || token.isBlank() || session == null) {
            clearTokenSession();
            return false;
        }
        String tokenHash = hashToken(token);
        TokenRecord record = withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT user_id, expires_at FROM sec_cli_sessions WHERE token_hash = ?")) {
                statement.setString(1, tokenHash);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        return null;
                    }
                    return new TokenRecord(result.getLong("user_id"), result.getLong("expires_at"));
                }
            }
        });
        Optional<User> user = record == null || record.expiresAt() <= System.currentTimeMillis()
                ? Optional.empty()
                : findUserById(new UserId(record.userId()));
        if (user.isEmpty()) {
            if (record != null) {
                deleteToken(tokenHash);
            }
            clearTokenSession();
            return false;
        }
        session.clear();
        User authenticatedUser = user.get();
        session.set(new LoginSession(authenticatedUser.getSubjectId().asUserId(), authenticatedUser.getName(),
                System.currentTimeMillis()));
        currentToken.set(token);
        return true;
    }

    @Override
    public void revoke(String token) {
        if (token != null && !token.isBlank()) {
            deleteToken(hashToken(token));
        }
        clearTokenSession();
    }

    @Override
    public int revokeAllForUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM sec_cli_sessions WHERE user_id = ?")) {
                statement.setLong(1, userId.value());
                return statement.executeUpdate();
            }
        });
    }

    @Override
    public Optional<String> currentToken() {
        return Optional.ofNullable(currentToken.get());
    }

    private void deleteToken(String tokenHash) {
        update("DELETE FROM sec_cli_sessions WHERE token_hash = ?", statement -> statement.setString(1, tokenHash));
    }

    private void clearTokenSession() {
        currentToken.remove();
        if (session != null) {
            session.clear();
        }
    }

    private static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private record TokenRecord(long userId, long expiresAt) {
    }

    @Override
    public boolean isLocked(UserId userId, long nowMillis) {
        Objects.requireNonNull(userId, "userId must not be null");
        return withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT locked_until FROM sec_login_lockouts WHERE user_id = ?")) {
                statement.setLong(1, userId.value());
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        return false;
                    }
                    if (result.getLong(1) > nowMillis) {
                        return true;
                    }
                }
            }
            try (PreparedStatement lockout = connection.prepareStatement(
                    "DELETE FROM sec_login_lockouts WHERE user_id = ?")) {
                lockout.setLong(1, userId.value());
                lockout.executeUpdate();
            }
            try (PreparedStatement failures = connection.prepareStatement(
                    "DELETE FROM sec_login_attempts WHERE user_id = ?")) {
                failures.setLong(1, userId.value());
                failures.executeUpdate();
            }
            return false;
        });
    }

    @Override
    public boolean recordFailure(
            UserId userId,
            long nowMillis,
            long windowMillis,
            int failureThreshold,
            long lockoutMillis) {
        Objects.requireNonNull(userId, "userId must not be null");
        return withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
                statement.setLong(1, 7_328_491_105_042_102L ^ userId.value());
                statement.execute();
            }
            boolean expiredLockout = false;
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT locked_until FROM sec_login_lockouts WHERE user_id = ? FOR UPDATE")) {
                statement.setLong(1, userId.value());
                try (ResultSet result = statement.executeQuery()) {
                    if (result.next()) {
                        if (result.getLong(1) > nowMillis) {
                            return true;
                        }
                        expiredLockout = true;
                    }
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM sec_login_lockouts WHERE user_id = ?")) {
                statement.setLong(1, userId.value());
                statement.executeUpdate();
            }
            if (expiredLockout) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM sec_login_attempts WHERE user_id = ?")) {
                    statement.setLong(1, userId.value());
                    statement.executeUpdate();
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM sec_login_attempts WHERE user_id = ? AND failed_at <= ?")) {
                statement.setLong(1, userId.value());
                statement.setLong(2, nowMillis - windowMillis);
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO sec_login_attempts(user_id, failed_at) VALUES (?, ?)")) {
                statement.setLong(1, userId.value());
                statement.setLong(2, nowMillis);
                statement.executeUpdate();
            }
            int count;
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM sec_login_attempts WHERE user_id = ?")) {
                statement.setLong(1, userId.value());
                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    count = result.getInt(1);
                }
            }
            if (count < failureThreshold) {
                return false;
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO sec_login_lockouts(user_id, locked_until) VALUES (?, ?) "
                            + "ON CONFLICT (user_id) DO UPDATE SET locked_until = EXCLUDED.locked_until")) {
                statement.setLong(1, userId.value());
                statement.setLong(2, Math.addExact(nowMillis, lockoutMillis));
                statement.executeUpdate();
            }
            return true;
        });
    }

    @Override
    public void reset(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM sec_login_attempts WHERE user_id = ?")) {
                statement.setLong(1, userId.value());
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM sec_login_lockouts WHERE user_id = ?")) {
                statement.setLong(1, userId.value());
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public UserId nextUserId() {
        return new UserId(nextId("user"));
    }

    @Override
    public GroupId nextGroupId() {
        return new GroupId(nextId("group"));
    }

    @Override
    public RightId nextRightId() {
        return new RightId(nextId("right"));
    }

    @Override
    public RoleId nextRoleId() {
        return new RoleId(nextId("role"));
    }

    @Override
    public PermissionId nextPermissionId() {
        return new PermissionId(nextId("permission"));
    }

    private long nextId(String sequence) {
        if (!List.of("user", "group", "right", "role", "permission").contains(sequence)) {
            throw new IllegalArgumentException("Unknown sequence: " + sequence);
        }
        return withConnection(connection -> {
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE sec_sequences SET sequence_value = sequence_value + 1 WHERE name = ?")) {
                update.setString(1, sequence);
                if (update.executeUpdate() != 1) {
                    throw new SQLException("Missing sequence: " + sequence);
                }
            }
            try (PreparedStatement select = connection.prepareStatement("SELECT sequence_value FROM sec_sequences WHERE name = ?")) {
                select.setString(1, sequence);
                try (ResultSet result = select.executeQuery()) {
                    if (!result.next()) {
                        throw new SQLException("Missing sequence: " + sequence);
                    }
                    return result.getLong(1);
                }
            }
        });
    }

    private boolean isRegistered(SecuredObjectId id) {
        return withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM sec_targets WHERE target_id = ? AND target_type = ?")) {
                statement.setLong(1, id.id());
                statement.setString(2, id.typeId());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next();
                }
            }
        });
    }

    private boolean exists(String table, long id) {
        if (!List.of("sec_users", "sec_groups", "sec_rights", "sec_roles", "sec_permissions").contains(table)) {
            throw new IllegalArgumentException("Unsupported table: " + table);
        }
        return withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM " + table + " WHERE id = ?")) {
                statement.setLong(1, id);
                try (ResultSet result = statement.executeQuery()) {
                    return result.next();
                }
            }
        });
    }

    private List<Permission> findPermissions(String where, Binder binder) {
        Graph graph = loadGraph();
        return withConnection(connection -> {
            List<Permission> permissions = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT id, subject_type, subject_id, authority_type, authority_id, target_id, target_type FROM sec_permissions" + where)) {
                binder.bind(statement);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        AbstractUser subject = "GROUP".equals(result.getString("subject_type"))
                                ? graph.groups.get(result.getLong("subject_id")) : graph.users.get(result.getLong("subject_id"));
                        AbstractRight authority = "ROLE".equals(result.getString("authority_type"))
                                ? graph.roles.get(result.getLong("authority_id")) : graph.rights.get(result.getLong("authority_id"));
                        if (subject != null && authority != null) {
                            permissions.add(new Permission(
                                    new PermissionId(result.getLong("id")), subject, authority,
                                    new SecuredObjectId(result.getLong("target_id"), result.getString("target_type"))));
                        }
                    }
                }
            }
            return permissions;
        });
    }

    private void bindPermissionTriple(
            PreparedStatement statement, AbstractUser subject, AbstractRight authority, SecuredObjectId target)
            throws SQLException {
        statement.setString(1, subject instanceof Group ? "GROUP" : "USER");
        statement.setLong(2, subject.getId());
        statement.setString(3, authority instanceof Role ? "ROLE" : "RIGHT");
        statement.setLong(4, authority.getId());
        statement.setLong(5, target.id());
        statement.setString(6, target.typeId());
    }

    private Graph loadGraph() {
        return withConnection(connection -> {
            Graph graph = new Graph();
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT id, name, password_hash, password_change_required FROM sec_users")) {
                while (result.next()) {
                    User user = new User(result.getLong("id"), result.getString("name"), result.getString("password_hash"));
                    if (result.getBoolean("password_change_required")) {
                        user.requirePasswordChange();
                    }
                    graph.users.put(user.getId(), user);
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT id, name, deleted FROM sec_groups")) {
                while (result.next()) {
                    Group group = new Group(result.getLong("id"), result.getString("name"));
                    if (result.getBoolean("deleted")) {
                        group.markDeleted();
                    }
                    graph.groups.put(group.getId(), group);
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT group_id, member_type, member_id FROM sec_group_members")) {
                while (result.next()) {
                    Group group = graph.groups.get(result.getLong("group_id"));
                    AbstractUser member = "GROUP".equals(result.getString("member_type"))
                            ? graph.groups.get(result.getLong("member_id")) : graph.users.get(result.getLong("member_id"));
                    if (group != null && member != null) {
                        group.addMember(member);
                    }
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT id, name, deleted FROM sec_rights")) {
                while (result.next()) {
                    Right right = new Right(result.getLong("id"), result.getString("name"));
                    if (result.getBoolean("deleted")) {
                        right.markDeleted();
                    }
                    graph.rights.put(right.getId(), right);
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT id, name, deleted FROM sec_roles")) {
                while (result.next()) {
                    Role role = new Role(result.getLong("id"), result.getString("name"));
                    if (result.getBoolean("deleted")) {
                        role.markDeleted();
                    }
                    graph.roles.put(role.getId(), role);
                }
            }
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(
                    "SELECT role_id, authority_type, authority_id FROM sec_role_rights")) {
                while (result.next()) {
                    Role role = graph.roles.get(result.getLong("role_id"));
                    AbstractRight child = "ROLE".equals(result.getString("authority_type"))
                            ? graph.roles.get(result.getLong("authority_id")) : graph.rights.get(result.getLong("authority_id"));
                    if (role != null && child != null) {
                        role.addRight(child);
                    }
                }
            }
            return graph;
        });
    }

    private void update(String sql, Binder binder) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                binder.bind(statement);
                statement.executeUpdate();
            }
            return null;
        });
    }

    private <T> T withConnection(SqlWork<T> work) {
        Transaction current = transaction.get();
        if (current != null) {
            try {
                return work.run(current.connection);
            } catch (SQLException failure) {
                current.rollbackOnly = true;
                throw databaseFailure("JDBC operation failed", failure);
            }
        }
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            if (previousAutoCommit) {
                connection.setAutoCommit(false);
            }
            try {
                T result = work.run(connection);
                if (previousAutoCommit) {
                    connection.commit();
                }
                return result;
            } catch (RuntimeException | Error failure) {
                if (previousAutoCommit) {
                    rollback(connection, failure);
                }
                throw failure;
            } catch (SQLException failure) {
                if (previousAutoCommit) {
                    rollback(connection, failure);
                }
                throw failure;
            } finally {
                if (previousAutoCommit) {
                    connection.setAutoCommit(true);
                }
            }
        } catch (SQLException failure) {
            throw databaseFailure("JDBC operation failed", failure);
        }
    }

    private static void rollback(Connection connection, Throwable failure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            failure.addSuppressed(rollbackFailure);
        }
    }

    private static IllegalStateException databaseFailure(String message, SQLException cause) {
        return new IllegalStateException(message, cause);
    }

    private static SQLException findSqlException(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SQLException sqlException) {
                return sqlException;
            }
            current = current.getCause();
        }
        return null;
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private static final class Transaction {
        private final Connection connection;
        private int depth = 1;
        private boolean rollbackOnly;
        private final List<AuditEvent> independentAuditEvents = new ArrayList<>();

        private Transaction(Connection connection) {
            this.connection = connection;
        }
    }

    private static final class Graph {
        private final Map<Long, User> users = new LinkedHashMap<>();
        private final Map<Long, Group> groups = new LinkedHashMap<>();
        private final Map<Long, Right> rights = new LinkedHashMap<>();
        private final Map<Long, Role> roles = new LinkedHashMap<>();
    }
}
