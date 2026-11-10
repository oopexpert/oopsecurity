# Technisches Design: Aenderungshistorie

## Grenzen und Datenfluss

1. `WebAdminServer` erzeugt pro Runtime-Generation ein Runtime-Buendel aus `SecurityAssembly` und `AuditHistoryStore`.
2. Der Store implementiert den vorhandenen Security-`AuditPort` als zusaetzlicher Sink und einen Web-Admin-eigenen Read-Port. Die Bibliotheks-Assembly bleibt verantwortlich fuer ihre transaktionale interne Audit-Persistenz; der Web-Sink zeigt publizierte Ereignisse und ist daher kein Commit-Ledger.
3. Ein Web-Admin-Application-Service erhaelt den aktiven `SecurityUseCase` und Read-Port. Er authorisiert mit `currentLogin`, Admin-Recht aus `getRights()` und `hasPermission` fuer den angemeldeten Subject auf dem `SecurityAssembly.rootTarget()`. Der HTTP-Handler ruft ausschliesslich den Service auf, liest keine Security-Repositories/Adapter und serialisiert dessen Web-View.
4. `RuntimeCoordinator` haelt und tauscht das Buendel unter derselben Lifecycle-Grenze. Reset startet eine frische Assembly und einen leeren frischen Verlauf und publiziert beide gemeinsam.

## Speicher und Seitenfolge

- Synchronisierter Ringpuffer mit maximal 10.000 `AuditEvent`-Eintraegen; jedes Publizieren erhaelt eine monotone interne Sequenz.
- Seite hat hoechstens 20 Events. Sortierung: `timestamp DESC`, dann Sequenz `DESC`.
- Opaquer signierter Cursor enthaelt Snapshot-Max-Sequenz und letzte Position (Zeitstempel/Sequenz), so dass neue Events spaetere Seiten nicht verschieben. Interne Sequenz bleibt aus der Response heraus.
- Retention kann einen noch nicht geladenen Event entfernen; Seiten koennen dadurch kuerzer sein. Dokumentation und UI bezeichnen dies als begrenzten Verlauf.
- API `GET /api/v1/audit-events?cursor=...`; kein `limit`-Parameter noetig, da der UI-Vertrag unveraenderlich 20 verlangt. Response: `{items:[{timestamp,principal,action,target,outcome}], nextCursor}`.

## Datenschutz / Darstellung

- Event-Inhalt wird serverseitig fuer sichtbare Felder normalisiert. Zielangaben werden, wo moeglich, mit aktuellen Use-Case-Views aufgeloest; bei geloeschten/fehlenden Zielen gibt es eine neutrale Bezeichnung ohne ID. Keine Roh-IDs an die UI.
- Frontend lokalisiert Zeitstempel, uebersetzt bekannte Action-/Outcome-Codes in fachlich lesbare Bezeichnungen und zeigt einen Hinweis, dass nur protokollierte Aktivitaeten der aktuellen Runtime ohne Diffs vorliegen.
- Der Navpunkt liegt in SYSTEM neben Administration. Die H1 ist "Aenderungshistorie". Einfache semantische Ereignisliste; jede Zeile zeigt Zeitpunkt, Principal, Aktion, Zielbezeichnung und Ergebnis.

## Implementierungspakete und Checks

- Serverpaket: Store/Port/Page-Model/Application-Service, Runtime-Buendel, geschuetzte Route, Query-Validierung, zielbezogene sichere Darstellung, Tests fuer Autorisierung, Snapshot/Sortierung/Retention/Reset.
- Frontendpaket: Navigation/Hash-Routing, Historienansicht, 20er-Append, Lade-/Leer-/Fehler-/Endzustand, zugreifbare Meldungen, Tests.
- Checks: Frontend `npm test -- --run`, `npm run typecheck`, `npm run build`; Server `mvn test` und `mvn package` nach Frontend-Build in `web-admin/server/`. PostgreSQL-Gates bleiben aus (Feature betrifft InMemory-Web-Admin).
