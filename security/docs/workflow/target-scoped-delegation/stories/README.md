# Uebersicht: Zielobjektbezogene Delegation (Release `security` 1.1.0)

Quelle: `../request.md` (Anfrage CheckIt, Abschnitte 5.1 bis 5.4 und Zusatzpunkte). Reine Bibliotheksaenderung in `security/`; UI-/UX-Kriterien entfallen.

## Stories und Reihenfolge

| Reihenfolge | Story | Anfrage | Prioritaet | Haengt ab von |
|---|---|---|---|---|
| 1 | [S1 Zielbezogenes Vergeben/Entziehen](S1-target-scoped-grant-revoke.md) | 5.1 | P1 Muss | - |
| 2 | [S2 Obergrenze vergebbarer Autoritaeten (Konfiguration, Persistenz, Migration 5 -> 6)](S2-grantable-authorities-ceiling.md) | 5.2 | P1 Muss | S1 |
| 3 | [S3 Audit-Erfolgsereignis](S3-audit-success-event.md) | 5.4 | P2 Soll | weich S2 (gemeinsame Schema-Version 6) |
| 4 | [S4 Seeder fuehrt Wurzel-Freigabe zusammen](S4-seeder-merge-root-allowed-authorities.md) | Zusatz | P2 Soll | - |
| 5 | [S5 Postgres wirft NotFoundException](S5-postgres-not-found-exception.md) | Zusatz | P3 Kann | - |
| 6 | [S6 Zielbezogenes Lesen](S6-target-scoped-read.md) | 5.3 | P3 Kann (zuletzt) | weich S1 |

Abweichung vom vorgeschlagenen Schnitt (begruendet): Der Zusatzpunkt wurde in **S4 (Seeder)** und **S5 (Postgres-Ausnahme)** getrennt, weil beide fachlich, in der Zielklasse (Application vs. Adapter) und im Risiko unabhaengig sind (INVEST: Independent/Small). Das Lesen (5.3) ist damit **S6**. Alle uebrigen Stories entsprechen dem Vorschlag.

Parallelisierbar: S4 und S5 jederzeit; S3 nach S2 (oder mit gemeinsamer Migration); S6 nach S1.

## Gemeinsame Testfigur

- Wurzel R (`SecuritySystem`), Mandanten C1, C2 (Typ `Client`), Benutzer u1, u2, u3.
- Rollen: **Manager** (enthaelt `SECURITY_PERMISSION_GRANT`, `SECURITY_PERMISSION_REVOKE`, `SECURITY_PERMISSION_READ` und alle Einzelrechte von Inspector), **Inspector** (Einzelrechte der Anwendung, z. B. Pruefen), **Security Administrator** (Systemrolle). Freigabe je Typ `Client` = {Manager, Inspector}; Wurzel = {Security Administrator}.
- Akteure: **Maria** = `Manager@C1`, kein Wurzelrecht, kein Administrator; **Walter** = `PERMISSION_GRANT`/`PERMISSION_REVOKE` (bzw. `PERMISSION_READ`) nur auf der Wurzel, kein Administrator; **Admin** = Security Administrator auf der Wurzel; **Anonym**.
- Pruefideen in den Stories: U = Unit-Test (Policy/Handler, ServiceHarness), I = `SecurityIntegrationTest` (InMemory), PG = PostgreSQL-Integrationstest (nur lokal gegen die Compose-Instanz Port 55433; CI startet keine Dienste).

## Querschnittskriterien (Definition of Done jeder Story)

- **Abwaertskompatibilitaet:** Wurzelrecht-Inhaber und Administratoren verhalten sich wie in `security:1.0.0`; Bestandstests bleiben unveraendert gruen. Oeffentliche Records und Ports (`AuditEvent`, `GrantPermissionCommand`, Views, `AllowedAuthoritiesPort`, `AuditPort`) werden nur additiv erweitert.
- **Dogfooding:** Jede neue Use-Case-Methode hat eine `SecurityAction` (Recht `SECURITY_<AKTION>`), Zuordnung in `SecurityRights` und den Guard als erste Anweisung; `UseCaseProtectionTest` (anonyme Aufrufer) gruen, neue Parametertypen in `dummy(...)` ergaenzt.
- **Keine Rechteausweitung / letzter Admin:** `assertNoEscalation`, `AdministrationPolicy` und `LastAdmin*Exception` bleiben wirksam; alle Verweigerungen erzeugen keine Teilzustaende (Rollback).
- **Architekturregeln:** Ports-and-Adapters-Richtung, Fachfehler als `SecurityDomainException`, Verdrahtung nur in `SecurityAssembly`, keine Runtime-Dependencies, Java 17, Bezeichner Englisch, Benutzertexte Deutsch.
- **InMemory = PostgreSQL:** Verhaltensparitaet ueber Paritaetstests fuer jede Story mit Persistenzbezug (S2 bis S6).
- **Tests:** mindestens ein Testfall je Aenderung an Domain-/Application-Logik; `mvn test` gruen; PostgreSQL-Gate lokal gegen die Testinstanz.
- **Loeschen entfernt Berechtigungen:** Austragen eines Mandanten und Loeschen eines Benutzers entfernt Berechtigungen weiterhin (Regression in S1-AC21, S6-AC15).
- **Release:** Minor `1.1.0` (`feat:`-Commits); Release-Hinweise nennen: Schema 5 -> 6 automatisch, kein Rueckweg auf 1.0.0 mit migrierter Datenbank, Seeder-Verhalten, `NotFoundException` statt `IllegalArgumentException` in Postgres, neue Methoden in `SecurityUseCase`. Die Version im Web-Admin wird nicht angefasst (separater Version-Pin-PR).

## Offene Annahmen (vom PO entschieden, zur Bestaetigung durch Architect/Strategist)

| Nr | Annahme | Story |
|---|---|---|
| A-1 | Alle Punkte 5.1 bis 5.4 und Zusatzpunkte erscheinen in einem Minor-Release; 5.3 zuletzt. Die schmale Benutzerabfrage entfaellt. | alle |
| A-2 | Halterrollen zaehlen nur, wenn sie das Vergabe- bzw. Entzugsrecht (transitiv, auch ueber Gruppen/verschachtelte Rollen) enthalten; die Autoritaet wird exakt verglichen. | S2 |
| A-3 | 5.2 begrenzt nur die **zielbezogene** Autorisierung. Wurzelrecht-Inhaber und Administratoren sind ausgenommen (Abwaertskompatibilitaet). | S2 |
| A-4 | "Nicht konfiguriert" gilt je (Halterrolle, Objekttyp) und bedeutet heutiges Verhalten; "leere Menge" ist eine bewusste Sperre; es gibt eine Funktion zum Entfernen der Konfiguration. Hat der Akteur das Recht nur direkt (ohne Halterrolle), greift die Obergrenze nicht. | S2 |
| A-5 | Konfiguration der Obergrenze zur Laufzeit ueber Use Cases mit eigenen `SecurityAction`s, nur fuer Administratoren; keine deklarative Konfiguration. | S2 |
| A-6 | 5.2 und 5.4 teilen die Schema-Version 6 (ein Migrationsschritt 5 -> 6); entfaellt die Abhaengigkeit, wenn S3 ohne Schemaaenderung auskommt. | S2, S3 |
| A-7 | Zielbezogen berechtigte Akteure erhalten bei nicht existierenden Zielen/Berechtigungen `AccessDeniedException` (kein Existenz-Orakel); Wurzelrecht-Inhaber behalten `NotFoundException` wie 1.0.0. | S1, S6 |
| A-8 | Der "existiert schon"-Zweig in `grantPermission` umgeht fuer zielbezogen berechtigte Akteure weder Eskalationspruefung noch Obergrenze. | S1, S2 |
| A-9 | Pro Vergabe/Entzug genau ein Erfolgsereignis; Idempotenz und Fehlschlaege erzeugen keines; Kaskadenloeschungen erzeugen (noch) keines. | S3 |
| A-10 | Das Zusammenfuehren im Seeder fuegt nur hinzu und entfernt nie. | S4 |

## Offene Fragen an den Architect

1. Pruefreihenfolge und Ausnahmeklassen (Zugriff, Existenz, Freigabe je Typ, Obergrenze, Eskalation) ohne Informationsabfluss; Ziel der `DENIED`-Entscheidungsereignisse bei zielbezogenen Aufrufen (S1-Q1).
2. Zielbezug beim Entzug, wenn das Ziel erst aus der Berechtigung bekannt ist, bei gleichzeitiger Guard-Regel "erste Anweisung" (S1).
3. Modellierung von Obergrenze, Port, Migrationsschritt 6, Loeschverhalten (S2-Q2) und Abbildung der Audit-Zusatzinformation (S3-Q1).
4. Quellkompatibilitaet bei neuen Methoden in `SecurityUseCase` (S2-Q3) und additiven Port-Aenderungen (S4).
5. Gruppen als Ziel (S1-Q2) und Existenzabfluss bei `getPermissions` fuer nicht existierende Subjekte (S6-Q2, Security).

## Naechste Schritte

Uebergabe der Story-Datei-Menge an `@architect` (technische Zerlegung, Pruefreihenfolgen, Migration) und an `@agile-manager` (Phasensteuerung, Reihenfolge S1 -> S2 -> S3/S4/S5 -> S6). Kein Scope-Konflikt mit der Strategie erkannt; `@strategist` nur bei Ablehnung von A-3 (Wurzelrecht-Ausnahme) zu beteiligen.
