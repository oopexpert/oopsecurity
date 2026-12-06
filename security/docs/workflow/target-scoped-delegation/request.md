# Anfrage: Zielobjektbezogene Delegation (Projekt CheckIt)

Quelle: Anfrage des Projekts CheckIt an `de.oopexpert.security:security` (Bezug: CheckIt-Spike gegen `security:1.0.0`).

## Ziel

Ein Akteur mit der Rolle "Manager" auf einem Mandanten (`Client`, ein registriertes `SecuredObject`) darf auf genau diesem Mandanten die Rolle "Inspector" vergeben und entziehen, aber weder "Manager" vergeben noch andere Mandanten oder die Wurzel beeinflussen noch Administrator werden. Die Rechtepruefung bleibt vollstaendig in der Bibliothek. Alle Aenderungen sind abwaertskompatibel: Anwendungen, die Rechte auf der Wurzel (`SecuritySystem`) halten, und Administratoren verhalten sich unveraendert.

## Vorschlaege der Anfrage (5.1 bis 5.4)

1. **5.1 Zielbezogenes Vergaberecht (Kern):** `grantPermission`/`revokePermission` sind erlaubt, wenn der Akteur `PERMISSION_GRANT` bzw. `PERMISSION_REVOKE` auf dem Zielobjekt ODER (wie bisher) auf der Wurzel besitzt. Eskalationspruefung (`assertNoEscalation`) bleibt unveraendert. Keine neue Vererbung.
2. **5.2 Obergrenze vergebbarer Autoritaeten (Kern):** je Halterrolle und Objekttyp eine Menge vergebbarer Autoritaeten (`grantable(Manager, Client) = {Inspector}`). Grant/Revoke pruefen zusaetzlich, ob die Autoritaet in der Menge mindestens einer Rolle des Akteurs auf dem Ziel liegt. Administratoren ausgenommen. Nicht konfiguriert = heutiges Verhalten. Entziehen nur fuer Autoritaeten, die der Akteur vergeben duerfte.
3. **5.3 Lesen je Zielobjekt:** `PERMISSION_READ` zielbezogen: `getUsersWithAuthority`, `getPermission(s)` fuer Berechtigungen auf diesem Ziel, wenn der Akteur das Leserecht auf dem Ziel besitzt; Berechtigungen anderer Ziele bleiben verborgen. Eine schmale Benutzerabfrage fuer die Auswahl ist ausdruecklich NICHT Teil dieser Lieferung (CheckIt stellt die Benutzerliste selbst bereit).
4. **5.4 Audit:** Vergabe-/Entzugsereignisse enthalten Benutzer, Autoritaet und Zielobjekt.
5. Zusatz: `SecuritySeeder` soll die Wurzel-Freigabe (`allowedAuthorities`) zusammenfuehren statt ueberschreiben; Postgres soll bei fehlendem Geschaeftsobjekt dieselbe fachliche Ausnahme (`NotFoundException`) werfen wie InMemory.

## Erwartete Tests (aus der Anfrage)

- Manager mit Vergaberecht auf Mandant 1 vergibt/entzieht `Inspector@1`: erlaubt.
- Derselbe Manager auf Mandant 2: `PrivilegeEscalationException`/`AccessDeniedException`.
- Derselbe Manager vergibt `Manager@1` oder entzieht einen Manager: verweigert (5.2).
- Manager vergibt Administratorrolle oder Rolle auf Wurzel: verweigert.
- Inhaber des Wurzelrechts (wie 1.0.0) und Administrator unveraendert.
- Lesen je Ziel (5.3): sieht nur Berechtigungen auf eigenem Ziel.
- Audit enthaelt Benutzer, Autoritaet, Ziel (5.4).
- Mandant oder Benutzer loeschen entfernt Berechtigungen weiterhin.

## Analyseergebnisse gegen die Quellen (1.0.0)

- `PermissionAndSecuredObjectHandler.grantPermission/revokePermission`: `guard.require(PERMISSION_GRANT|REVOKE, rootTarget)` als erste Anweisung; danach Eskalationspruefung `SecurityAccessPolicy.assertNoEscalation` (Administratoren ausgenommen). Der Zweig "Permission existiert schon" in `grantPermission` kehrt vor der Eskalationspruefung zurueck.
- `getUsersWithAuthority`, `requireReadAccessTo` (nur fuer fremde Subjekte) verlangen `PERMISSION_READ` auf der Wurzel.
- Audit: nur Guard-Entscheidung (`ALLOWED`/`DENIED`, Ziel = Wurzel); kein Erfolgsereignis fuer Grant/Revoke. `AuditEvent` ist ein oeffentlicher Record ohne Detailfeld; `sec_audit_events` hat keine Spalte dafuer.
- `allowedAuthorities` ist je Objekttyp (`AllowedAuthoritiesPort`, Tabelle `sec_allowed_authorities`), nicht je Akteur.
- PostgreSQL-Schema ist versioniert (`SCHEMA_VERSION = 5`), Migrationskette in `PostgresSecurityStore.migrateSchema`, automatisch beim Start unter Advisory-Lock.
- `SecuritySeeder` Zeile 92 ueberschreibt die Wurzel-Freigabe bei jedem Start.
- `PostgresSecurityStore` Zeile ~1019 wirft `IllegalArgumentException("Business object is not available")`.

## Annahmen (vom Manager gesetzt, da keine Rueckmeldung zu den offenen Punkten)

- Alle Punkte 5.1 bis 5.4 plus Zusatzpunkte werden in einem Minor-Release (`security` 1.1.0) geliefert; 5.3 als letzte, niedrigstpriorisierte Story.
- Die schmale Benutzerauswahl-Abfrage entfaellt.
- Halterrollen in 5.2 zaehlen nur, wenn sie selbst das Vergabe-/Entzugsrecht enthalten; Vergleich der Autoritaet exakt (nicht per Enthaltensein).
- 5.2 und 5.4 teilen sich eine Schema-Migration (Version 6).
