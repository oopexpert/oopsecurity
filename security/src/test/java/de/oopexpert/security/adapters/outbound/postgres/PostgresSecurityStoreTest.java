package de.oopexpert.security.adapters.outbound.postgres;

import de.oopexpert.security.ports.outbound.BusinessObjectResolverPort;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PostgresSecurityStoreTest {

    @Test
    void commitsSuccessfulWork() {
        AtomicInteger commits = new AtomicInteger();
        AtomicInteger rollbacks = new AtomicInteger();
        PostgresSecurityStore store = store(connection(commits, rollbacks));

        String result = store.execute(() -> "completed");

        assertEquals("completed", result);
        assertEquals(1, commits.get());
        assertEquals(0, rollbacks.get());
    }

    @Test
    void rollsBackFailedWork() {
        AtomicInteger commits = new AtomicInteger();
        AtomicInteger rollbacks = new AtomicInteger();
        PostgresSecurityStore store = store(connection(commits, rollbacks));

        assertThrows(IllegalArgumentException.class, () -> store.execute(() -> {
            throw new IllegalArgumentException("failure");
        }));

        assertEquals(0, commits.get());
        assertEquals(1, rollbacks.get());
    }

    @Test
    void caughtNestedFailureStillMarksTransactionRollbackOnly() {
        AtomicInteger commits = new AtomicInteger();
        AtomicInteger rollbacks = new AtomicInteger();
        PostgresSecurityStore store = store(connection(commits, rollbacks));

        assertThrows(IllegalStateException.class, () -> store.execute(() -> {
            try {
                store.execute(() -> {
                    throw new IllegalArgumentException("nested failure");
                });
            } catch (IllegalArgumentException ignored) {
                // A failed nested unit of work must not allow the outer transaction to commit.
            }
            return null;
        }));

        assertEquals(0, commits.get());
        assertEquals(1, rollbacks.get());
    }

    private static PostgresSecurityStore store(Connection connection) {
        DataSource source = (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getConnection" -> connection;
                    case "getLogWriter", "getLoginTimeout" -> null;
                    case "isWrapperFor" -> false;
                    case "unwrap" -> throw new SQLException("Not a wrapper");
                    case "getParentLogger" -> Logger.getGlobal();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return new PostgresSecurityStore(source, id -> java.util.Optional.empty(), null, false);
    }

    private static Connection connection(AtomicInteger commits, AtomicInteger rollbacks) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAutoCommit" -> true;
                    case "setAutoCommit", "close" -> null;
                    case "commit" -> {
                        commits.incrementAndGet();
                        yield null;
                    }
                    case "rollback" -> {
                        rollbacks.incrementAndGet();
                        yield null;
                    }
                    case "isClosed" -> false;
                    case "isWrapperFor" -> false;
                    case "unwrap" -> throw new SQLException("Not a wrapper");
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
