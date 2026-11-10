# Orchestrierungsstatus: Aenderungshistorie

## Auftrag und Status

Eine neue Web-Admin-Navigation und Ansicht soll vorhandene Audit-Ereignisse der aktuellen Demo-Laufzeit chronologisch neu nach alt darstellen, in 20er-Chunks mit "Mehr laden".

**Status:** Umsetzung und automatisierte Verifikation abgeschlossen; Browser-/Screenreader-Restpruefungen offen.

**Annahme:** "Aenderungshistorie" zeigt protokollierte Aktivitaeten (`AuditEvent`), nicht Vorher-/Nachher-Diffs. Der Verlauf ist fluechtig, auf 10.000 Ereignisse begrenzt und nur fuer Security-Administratoren sichtbar.

## Entscheidungen

- Die bestehende Web-Admin-Strategie wurde auf ausdruecklichen Nutzerwunsch eng erweitert: Nur ein lokaler, schreibgeschuetzter Audit-Verlauf der aktuellen Runtime ist IN.
- Die Bibliotheks-API und `SecurityUseCase` bleiben unveraendert; der Web-Admin erhaelt einen eigenen Read-Port/Query-Service und InMemory-Audit-Sink.
- Eine Runtime-Generation umfasst Security-Assembly und Historien-Speicher; Reset tauscht beide gemeinsam.
- Seitenfolge ist Snapshot-basiert, sortiert nach Timestamp absteigend und interner Publish-Sequenz absteigend; 20 pro Seite, maximal 10.000 gehaltene Events.
- Ein Web-Admin-Audit-Sink sieht veroeffentlichte Ereignisse auch dann, wenn eine danach zurueckgerollte Bibliothekstransaktion sie nicht committet. UI und Doku behaupten daher keine transaktional vollstaendige Historie.
- Technische Ziel-IDs werden nicht als sichtbare UI-Texte ausgegeben. Namen werden soweit moeglich aufgeloest; fehlende Ziele erhalten eine neutrale lesbare Bezeichnung.

## Phasen, Artefakte und Uebergaben

| Phase | Status | Artefakt |
|---|---|---|
| Bestand / Scope | abgeschlossen | `../web-admin/strategy.md`, `.opencode`-Strategist-Review (Uebergabe) |
| Story / UX | abgeschlossen | `story.md` |
| Technisches Design | abgeschlossen | `design.md` |
| Umsetzung | abgeschlossen | `web-admin/server/.../AuditEventStore.java`, `AuditReadPort.java`, `AuditQueryService.java`, `RuntimeCoordinator.java`, `WebAdminServer.java`; `web-admin/frontend/src/web-admin.tsx`, `style.css`, `web-admin.test.tsx`; API-Vertrag aktualisiert |
| Verifikation | abgeschlossen mit manuellen Restpruefungen | Server `mvn test`: BUILD SUCCESS, 32 Tests; Frontend 80 Tests, Typecheck und Build bestanden; `git diff --check` bestanden |

## Checks und offene Punkte

- Zu Beginn vorhandene Aenderungen in `AGENTS.md`, `web-admin/frontend/src/style.css`, `web-admin/frontend/src/web-admin.tsx`, `web-admin/frontend/src/web-admin.test.tsx`, `security/docs/workflow/navigation-structure/`, `security/docs/workflow/relationship-stable-layout/` und `security/docs/workflow/web-admin-ui-consistency/` nicht zuruecksetzen.
- Die Historie zeigt nur veroeffentlichte Audit-Ereignisse des aktuellen Runtime-Sinks; sie ist wegen moeglicher spaeterer Transaktions-Rollbacks kein commit-verifiziertes Ledger.
- Server-Tests liefen auf einem temporaeren Port; Listener auf 8081/5175 und ein moeglicher laufender Demo-Prozess wurden nicht beendet. Vor einem manuellen Server-Neustart Prozesslage klaeren.
- Nicht manuell geprueft: Browserdarstellung, responsive Umbruch, Tastaturablauf, Screenreader-Ausgabe und Verhalten bei 200-%-Zoom.
- Keine Bibliotheks- oder Showcase-Aenderung, keine Commits/Pushes/Releases.
