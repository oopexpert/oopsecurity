package de.oopexpert.security.webadmin;

import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuntimeCoordinatorTest {
    @Test
    void concurrentResetReservationsAllowOnlyOneFactoryAndPasswordEmission() throws Exception {
        SecurityAssembly original = assembly("original-password-123");
        AtomicInteger factoryCalls = new AtomicInteger();
        AtomicInteger passwordEmissions = new AtomicInteger();
        RuntimeCoordinator coordinator = new RuntimeCoordinator(original, () -> {
            factoryCalls.incrementAndGet();
            return assembly("fresh-password-123");
        }, password -> passwordEmissions.incrementAndGet(), () -> true);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> reserveReset(coordinator, ready, start));
            Future<Boolean> second = executor.submit(() -> reserveReset(coordinator, ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int acceptedReservations = (first.get(5, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(5, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, acceptedReservations);
            assertEquals("COMPLETED", coordinator.resetReserved());
            assertEquals(1, factoryCalls.get());
            assertEquals(1, passwordEmissions.get());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void outputFailureKeepsOriginalAssemblyActiveAndReportsCredentialHandoffFailure() {
        SecurityAssembly original = assembly("original-password-123");
        RuntimeCoordinator coordinator = new RuntimeCoordinator(original,
                () -> assembly("fresh-password-123"), password -> {
                    throw new IllegalStateException("output failed");
                }, () -> true);
        reserveReset(coordinator);

        WebException exception = assertThrows(WebException.class, coordinator::resetReserved);
        assertEquals("RESET_CREDENTIAL_OUTPUT_FAILED", exception.code);

        try (RuntimeCoordinator.Lease lease = coordinator.acquire()) {
            assertSame(original, lease.assembly);
        }
    }

    @Test
    void resetCleanupRunsBeforeFreshAssemblyBecomesAvailable() {
        SecurityAssembly original = assembly("original-password-123");
        AtomicInteger cleanupCalls = new AtomicInteger();
        RuntimeCoordinator coordinator = new RuntimeCoordinator(original,
                () -> assembly("fresh-password-123"), password -> { }, () -> true);
        reserveReset(coordinator);

        assertEquals("COMPLETED", coordinator.resetReserved(cleanupCalls::incrementAndGet));

        try (RuntimeCoordinator.Lease lease = coordinator.acquire()) {
            assertEquals(1, cleanupCalls.get());
            assertTrue(lease.assembly != original);
        }
    }

    @Test
    void resetAcquisitionReportsConflictWhileResetIsPending() {
        RuntimeCoordinator coordinator = new RuntimeCoordinator(assembly("original-password-123"),
                () -> assembly("fresh-password-123"));
        reserveReset(coordinator);

        WebException exception = assertThrows(WebException.class, coordinator::acquireForReset);

        assertEquals(409, exception.status);
        assertEquals("RESET_ALREADY_PENDING", exception.code);
        assertEquals("RESET_PENDING", assertThrows(WebException.class, coordinator::acquire).code);
    }

    @Test
    void missingConsoleFailsWithoutPublishingFreshRuntime() {
        SecurityAssembly original = assembly("original-password-123");
        AtomicInteger factoryCalls = new AtomicInteger();
        AtomicInteger passwordEmissions = new AtomicInteger();
        RuntimeCoordinator coordinator = new RuntimeCoordinator(original, () -> {
            factoryCalls.incrementAndGet();
            return assembly("fresh-password-123");
        }, password -> passwordEmissions.incrementAndGet(), () -> false);
        reserveReset(coordinator);

        WebException exception = assertThrows(WebException.class, coordinator::resetReserved);
        assertEquals("RESET_FAILED", exception.code);

        assertEquals(1, factoryCalls.get());
        assertEquals(0, passwordEmissions.get());
        try (RuntimeCoordinator.Lease lease = coordinator.acquire()) {
            assertSame(original, lease.assembly);
        }
    }

    private boolean reserveReset(RuntimeCoordinator coordinator, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        try (RuntimeCoordinator.Lease ignored = coordinator.acquire()) {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            coordinator.markResetPending();
            return true;
        } catch (WebException exception) {
            assertEquals("RESET_ALREADY_PENDING", exception.code);
            return false;
        }
    }

    private void reserveReset(RuntimeCoordinator coordinator) {
        try (RuntimeCoordinator.Lease ignored = coordinator.acquire()) {
            coordinator.markResetPending();
        }
    }

    private SecurityAssembly assembly(String password) {
        return SecurityAssembly.create(new SecurityConfig(password, null));
    }
}
