# Release-Hinweise security 1.1.0: Zielobjektbezogene Delegation

## Neu

- **Zielbezogenes Vergeben/Entziehen:** `grantPermission`/`revokePermission` sind erlaubt, wenn der Akteur `PERMISSION_GRANT` bzw. `PERMISSION_REVOKE` auf dem Zielobjekt oder (wie bisher) auf der Wurzel besitzt. Das Zielrecht gilt nur fuer dieses Zielobjekt (keine Vererbung). Eskalationspruefung und Typfreigabe bleiben unveraendert. Zielbezogene Akteure erhalten bei fehlendem Recht, fremdem oder unbekanntem Ziel und unbekannter Berechtigung dieselbe `AccessDeniedException` (kein Existenz-Orakel).
- **Obergrenze vergebbarer Autoritaeten:** Je Halterrolle und Objekttyp kann eine Menge vergebbarer Autoritaeten konfiguriert werden (`setGrantableAuthorities`, `getGrantableAuthorities`, `clearGrantableAuthorities`, CLI `grantable-authorities`). Sie begrenzt Vergabe und Entzug im zielbezogenen Pfad. Administratoren und Inhaber des Wurzelrechts sind ausgenommen. Nicht konfiguriert bedeutet unveraendertes Verhalten; eine leere Menge sperrt.
- **Zielbezogenes Lesen:** `getPermission`, `getPermissions` und `getUsersWithAuthority` mit `PERMISSION_READ` auf dem Zielobjekt; Berechtigungen anderer Ziele bleiben verborgen.
- **Audit:** Vergabe und Entzug erzeugen `SUCCESS`-Ereignisse mit Benutzer, Autoritaet und Ziel. `AuditEvent` hat die zusaetzliche Komponente `details` (der Fuenf-Argument-Konstruktor bleibt).
- **Seeder:** Die Freigabe des Wurzeltyps wird zusammengefuehrt statt ueberschrieben (nur Ergaenzen der Administratorrolle).
- **PostgreSQL:** `NotFoundException` statt `IllegalArgumentException` bei fehlendem Geschaeftsobjekt (gleich wie InMemory).

## Zu beachten (Upgrade)

- **Schema 5 -> 6** (PostgreSQL) wird beim Start automatisch und additiv migriert (zwei neue Tabellen, Spalte `details` in `sec_audit_events`). Ein Rueckweg auf 1.0.0 ist danach nicht moeglich; vorher Backup erstellen.
- **Quellinkompatibilitaet fuer Fremdimplementierer:** `SecurityUseCase` hat drei neue abstrakte Methoden; der Konstruktor von `SecurityApplicationService` hat einen zusaetzlichen Parameter (`GrantableAuthoritiesPort`). Anwendungen, die nur `SecurityAssembly` nutzen, sind nicht betroffen.
- **Neue Systemrechte** `SECURITY_GRANTABLE_AUTHORITIES_READ/_SET/_CLEAR` werden vom Seeder der Administratorrolle zugewiesen (auch in Bestandsinstallationen).
- **Audit-Auswerter:** `DENIED`-Ereignisse zielbezogener Aufrufe koennen ein Nicht-Wurzel-Ziel tragen; Wurzel-Vergaben/-Entzuege erzeugen neu `SUCCESS`-Ereignisse; anonyme Lesezugriffe auf `getPermission(s)` erzeugen `DENIED`.

## Betriebsempfehlungen und Grenzen

- **Fail-open:** Eine Halterrolle, die `PERMISSION_GRANT/REVOKE` (auch ueber verschachtelte Rollen) enthaelt, aber fuer den Typ nicht konfiguriert ist, bleibt unbeschraenkt und hebt die Obergrenze einer konfigurierten Rolle auf, wenn der Akteur beide haelt. Fuer jede delegierende Rolle und jeden Typ explizit konfigurieren.
- Die Obergrenze erfasst keine Gruppenmitgliedschaften und keine Rollenaenderungen. Delegierende Rollen sollen kein `GROUP_MEMBER_*` und kein `ROLE_*` enthalten.
- Verweigerungen durch Eskalationspruefung oder Obergrenze werden wie bisher nicht protokolliert (Rollback verwirft das Entscheidungsereignis).
- Der Lock gilt je JVM; mehrere Instanzen gegen dieselbe Datenbank serialisieren Konfigurationsaenderungen und parallele Vergaben nicht.
- `web-admin` bleibt unveraendert; ein Version-Pin erfolgt in einem separaten PR.
