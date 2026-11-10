package de.oopexpert.security.webadmin;

import de.oopexpert.security.domain.model.AuditEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuditEventStoreTest {
    @Test
    void retainsOnlyTheLatestTenThousandEventsWithMonotoneSequences() {
        AuditEventStore store = new AuditEventStore();
        for (int index = 0; index <= AuditEventStore.CAPACITY; index++) {
            store.publish(event(index));
        }

        AuditReadPort.AuditSnapshot snapshot = store.snapshot();

        assertEquals(AuditEventStore.CAPACITY, snapshot.events().size());
        assertEquals(AuditEventStore.CAPACITY + 1L, snapshot.highestSequence());
        assertEquals(2L, snapshot.events().get(0).sequence());
        assertEquals(AuditEventStore.CAPACITY + 1L,
                snapshot.events().get(snapshot.events().size() - 1).sequence());
    }

    private AuditEvent event(long timestamp) {
        return new AuditEvent(timestamp, "sample", "ACTION", "Target#1", AuditEvent.Outcome.SUCCESS);
    }
}
