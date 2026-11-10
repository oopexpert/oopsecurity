package de.oopexpert.security.webadmin;

import de.oopexpert.security.domain.model.AuditEvent;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

/** Reads a stable, newest-first page from one runtime's published-event history. */
final class AuditQueryService {
    static final int PAGE_SIZE = 20;
    private static final Comparator<AuditReadPort.SequencedAuditEvent> NEWEST_FIRST =
            Comparator.comparingLong((AuditReadPort.SequencedAuditEvent item) -> item.event().timestamp())
                    .thenComparingLong(AuditReadPort.SequencedAuditEvent::sequence).reversed();
    private final AuditReadPort auditReadPort;

    AuditQueryService(AuditReadPort auditReadPort) {
        this.auditReadPort = auditReadPort;
    }

    AuditPage page(String cursor) {
        AuditReadPort.AuditSnapshot snapshot = auditReadPort.snapshot();
        CursorPosition position = cursor == null ? null : decode(cursor, snapshot);
        long snapshotSequence = position == null ? snapshot.highestSequence() : position.snapshotSequence();
        if (position != null && !snapshot.events().isEmpty()
                && snapshot.events().get(0).sequence() > position.sequence()) {
            throw new WebException(400, "INVALID_CURSOR", "Der Seitenzeiger ist nicht mehr gueltig.");
        }
        List<AuditReadPort.SequencedAuditEvent> matching = snapshot.events().stream()
                .filter(item -> item.sequence() <= snapshotSequence)
                .filter(item -> position == null || isAfterCursor(item, position))
                .sorted(NEWEST_FIRST)
                .toList();
        List<AuditReadPort.SequencedAuditEvent> selected = matching.stream().limit(PAGE_SIZE).toList();
        String nextCursor = matching.size() > PAGE_SIZE
                ? encode(selected.get(selected.size() - 1), snapshot)
                : null;
        return new AuditPage(selected.stream().map(item -> toView(item.event())).toList(), nextCursor);
    }

    private boolean isAfterCursor(AuditReadPort.SequencedAuditEvent item, CursorPosition position) {
        return item.event().timestamp() < position.timestamp()
                || item.event().timestamp() == position.timestamp() && item.sequence() < position.sequence();
    }

    private String encode(AuditReadPort.SequencedAuditEvent item, AuditReadPort.AuditSnapshot snapshot) {
        String value = snapshot.generation() + ":" + item.event().timestamp() + ":" + item.sequence() + ":" + snapshot.highestSequence();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private CursorPosition decode(String cursor, AuditReadPort.AuditSnapshot snapshot) {
        try {
            if (cursor.isBlank() || cursor.length() > 256) throw new IllegalArgumentException();
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = decoded.split(":", -1);
            if (parts.length != 4 || !parts[0].equals(snapshot.generation())) throw new IllegalArgumentException();
            long timestamp = Long.parseLong(parts[1]);
            long sequence = Long.parseLong(parts[2]);
            long snapshotSequence = Long.parseLong(parts[3]);
            if (sequence < 1 || snapshotSequence < sequence || snapshotSequence > snapshot.highestSequence())
                throw new IllegalArgumentException();
            boolean cursorEventExists = snapshot.events().stream().anyMatch(item -> item.sequence() == sequence
                    && item.event().timestamp() == timestamp);
            if (!cursorEventExists) throw new IllegalArgumentException();
            return new CursorPosition(timestamp, sequence, snapshotSequence);
        } catch (RuntimeException exception) {
            throw new WebException(400, "INVALID_CURSOR", "Der Seitenzeiger ist ungueltig.");
        }
    }

    private AuditEventView toView(AuditEvent event) {
        return new AuditEventView(event.timestamp(), readablePrincipal(event.principal()),
                readableAction(event.action()), readableTarget(event.target()), readableOutcome(event.outcome()));
    }

    private String readablePrincipal(String principal) {
        return principal == null || principal.isBlank() ? "Nicht angemeldet" : principal;
    }

    private String readableAction(String action) {
        return switch (action) {
            case "GROUP_CREATE" -> "Gruppe erstellen";
            case "GROUP_UPDATE" -> "Gruppe geaendert";
            case "GROUP_DELETE" -> "Gruppe geloescht";
            case "USER_CREATE" -> "Benutzer erstellen";
            case "USER_UPDATE" -> "Benutzer geaendert";
            case "USER_DELETE" -> "Benutzer geloescht";
            case "ROLE_CREATE" -> "Rolle erstellen";
            case "ROLE_UPDATE" -> "Rolle geaendert";
            case "ROLE_DELETE" -> "Rolle geloescht";
            case "RIGHT_CREATE" -> "Recht erstellen";
            case "RIGHT_UPDATE" -> "Recht geaendert";
            case "RIGHT_DELETE" -> "Recht geloescht";
            case "LOGIN" -> "Anmeldung";
            case "CHANGE_OWN_PASSWORD" -> "Eigenes Passwort geaendert";
            default -> action.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        };
    }

    private String readableTarget(String target) {
        if (target == null || target.isBlank()) return "Allgemeine Sicherheitsaktion";
        String type = target.contains("#") ? target.substring(0, target.indexOf('#')) : target;
        if (type.equals("demo.document")) return "Demo-Dokument";
        if (type.endsWith("SecuritySystem")) return "Security-System";
        if (type.equals("User")) return "Benutzerkonto";
        if (type.equals("Group")) return "Gruppe";
        if (type.equals("Right")) return "Recht";
        if (type.equals("Role")) return "Rolle";
        return "Sicherheitsobjekt";
    }

    private String readableOutcome(AuditEvent.Outcome outcome) {
        return switch (outcome) {
            case ALLOWED -> "Erlaubt";
            case DENIED -> "Abgelehnt";
            case SUCCESS -> "Erfolgreich";
            case FAILURE -> "Fehlgeschlagen";
        };
    }

    record AuditEventView(long timestamp, String principal, String action, String target, String outcome) { }
    record AuditPage(List<AuditEventView> items, String nextCursor) { }
    private record CursorPosition(long timestamp, long sequence, long snapshotSequence) { }
}
