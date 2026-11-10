package de.oopexpert.security.webadmin;

import de.oopexpert.security.domain.model.AuditEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditQueryServiceTest {
    @Test
    void pagesNewestFirstWithSequenceAsStableTimestampTieBreaker() {
        AuditEventStore store = new AuditEventStore();
        for (int index = 0; index < 21; index++) store.publish(event(10_000, "EVENT_" + index));
        AuditQueryService service = new AuditQueryService(store);

        AuditQueryService.AuditPage first = service.page(null);
        AuditQueryService.AuditPage second = service.page(first.nextCursor());

        assertEquals(20, first.items().size());
        assertEquals("event 20", first.items().get(0).action());
        assertEquals("event 1", first.items().get(19).action());
        assertEquals("event 0", second.items().get(0).action());
        assertNull(second.nextCursor());
    }

    @Test
    void nextCursorKeepsFirstPageSnapshotAndRejectsMalformedOrOtherGenerationCursor() {
        AuditEventStore firstStore = new AuditEventStore();
        for (int index = 0; index < 21; index++) firstStore.publish(event(index, "ACTION"));
        AuditQueryService firstService = new AuditQueryService(firstStore);
        String cursor = firstService.page(null).nextCursor();
        firstStore.publish(event(30, "LATER"));

        AuditQueryService.AuditPage second = firstService.page(cursor);

        assertEquals(1, second.items().size());
        assertEquals("action", second.items().get(0).action());
        assertThrows(WebException.class, () -> firstService.page("not-a-cursor"));
        assertThrows(WebException.class, () -> new AuditQueryService(new AuditEventStore()).page(cursor));
    }

    @Test
    void cursorIsRejectedAfterItsAnchorEventHasBeenEvicted() {
        AuditEventStore store = new AuditEventStore();
        for (int index = 0; index < 21; index++) store.publish(event(index, "ACTION"));
        AuditQueryService service = new AuditQueryService(store);
        String cursor = service.page(null).nextCursor();
        for (int index = 0; index < AuditEventStore.CAPACITY; index++) store.publish(event(100 + index, "LATER"));

        WebException exception = assertThrows(WebException.class, () -> service.page(cursor));

        assertEquals(400, exception.status);
        assertEquals("INVALID_CURSOR", exception.code);
    }

    @Test
    void visibleFieldsAreReadableAndNeverExposeTargetIdentifiers() {
        AuditEventStore store = new AuditEventStore();
        store.publish(new AuditEvent(1, "alice", "USER_CREATED", "User#987654", AuditEvent.Outcome.SUCCESS));

        AuditQueryService.AuditEventView view = new AuditQueryService(store).page(null).items().get(0);

        assertEquals("Benutzerkonto", view.target());
        assertEquals("user created", view.action());
        assertEquals("Erfolgreich", view.outcome());
        assertTrue(!view.target().contains("987654"));
    }

    private AuditEvent event(long timestamp, String action) {
        return new AuditEvent(timestamp, "sample", action, "Target#1", AuditEvent.Outcome.SUCCESS);
    }
}
