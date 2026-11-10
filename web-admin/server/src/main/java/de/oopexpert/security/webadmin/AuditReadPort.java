package de.oopexpert.security.webadmin;

import java.util.List;

interface AuditReadPort {
    AuditSnapshot snapshot();

    record AuditSnapshot(String generation, long highestSequence, List<SequencedAuditEvent> events) { }

    record SequencedAuditEvent(long sequence, de.oopexpert.security.domain.model.AuditEvent event) { }
}
