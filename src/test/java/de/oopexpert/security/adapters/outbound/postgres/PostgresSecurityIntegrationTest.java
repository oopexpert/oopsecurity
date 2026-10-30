package de.oopexpert.security.adapters.outbound.postgres;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.ids.GroupId;
import de.oopexpert.security.domain.model.ids.SubjectId;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.inbound.command.AddMemberCommand;
import de.oopexpert.security.ports.inbound.command.ChangeOwnPasswordCommand;
import de.oopexpert.security.ports.inbound.command.CreateGroupCommand;
import de.oopexpert.security.ports.inbound.command.CreateUserCommand;
import de.oopexpert.security.ports.inbound.command.LoginCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfSystemProperty(named = "security.postgres.tests", matches = "true")
class PostgresSecurityIntegrationTest {

    private static final String JDBC_URL = System.getenv().getOrDefault(
            "SECURITY_POSTGRES_URL", "jdbc:postgresql://localhost:55432/security_it");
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

        SecurityAssembly second = SecurityAssembly.create(config.withInitialAdminPassword("ignored-initial"));
        second.useCase().login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, "admin-secret"));
        assertEquals("postgres_user", second.useCase().getUser(userId).orElseThrow().name());
        assertEquals("postgres_group", second.useCase().getGroup(groupId).orElseThrow().name());
        assertEquals(1, second.useCase().getGroup(groupId).orElseThrow().members().size());
        assertEquals(2, second.useCase().getRoles().size());
        assertEquals(new UserId(3), second.useCase().createUser(new CreateUserCommand("next_user", "next-secret")).id());
    }

    @Test
    void databaseRollsBackMutationsWhenUnitOfWorkFails() {
        PostgresSecurityStore store = new PostgresSecurityStore(dataSource(), id -> java.util.Optional.empty());
        assertThrows(IllegalStateException.class, () -> store.execute(() -> {
            store.nextUserId();
            throw new IllegalStateException("rollback");
        }));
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
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setURL(JDBC_URL);
        source.setUser(JDBC_USER);
        source.setPassword(JDBC_PASSWORD);
        return source;
    }
}
