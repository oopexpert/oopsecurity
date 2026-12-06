# S2: Obergrenze vergebbarer Autoritaeten je Halterrolle und Objekttyp (Anfrage 5.2)

Bezug: `request.md` Abschnitt 5.2. Testfigur: `README.md`.

## Zweck/Nutzen

Ein Manager darf auf seinem Mandanten nur das vergeben und entziehen, was fachlich vorgesehen ist (`Inspector`), nicht die eigene Rolle `Manager` weiterreichen und nicht entziehen, was er nicht vergeben duerfte. S1 allein loest das nicht, weil die Eskalationspruefung nur "kann der Akteur selbst" pruefen; ein Manager besitzt alle Rechte von `Manager` und duerfte sie daher sonst weitergeben.

## Story-Text

Als **Betreiber/Administrator einer Anwendung** moechte ich je **Halterrolle und Objekttyp** eine Menge vergebbarer Autoritaeten festlegen (z. B. `grantable(Manager, Client) = {Inspector}`), die Vergabe und Entzug zusaetzlich begrenzt, damit delegierende Rollen nur die vorgesehenen Rollen weitergeben koennen und die Konfiguration dauerhaft (auch in PostgreSQL) gespeichert und beim Upgrade migriert wird.

## Prioritaet und INVEST

- **Prioritaet: P1 (Muss, Kern).** Zweite Kernforderung der Anfrage; ohne sie ist die Delegation nicht sicher einsetzbar.
- Independent: haengt fachlich von S1 ab (Begrenzung wirkt auf zielbezogene Autorisierung), Persistenz/Konfiguration aber eigenstaendig. Negotiable: Form der Konfigurations-API, Port-Zuschnitt, Tabellendesign beim Architect. Valuable: sichere Delegation. Estimable: Domain-Regel, ein neuer Port, ein Migrationsschritt, zwei Use-Case-Methoden. Small genug, weil Audit (S3) und Lesen (S6) ausgenommen sind; falls zu gross, trennbar in S2a (Regel + InMemory) und S2b (Persistenz/Migration) - das PO-Votum ist: zusammen liefern, weil ohne Persistenz unbrauchbar. Testable: Matrix Akteur x Autoritaet x Operation; Migrationstest Schema 5 -> 6.

## Akzeptanzkriterien (Given/When/Then)

Fachliche Regel (zur Eindeutigkeit):
- *Halterrollen von Maria auf Ziel T* = Rollen, die Maria auf T direkt, ueber Gruppen oder verschachtelte Rollen zukommen **und** das fuer die Operation noetige Recht (`PERMISSION_GRANT` bei Vergabe, `PERMISSION_REVOKE` bei Entzug) enthalten.
- Die Obergrenze greift nur, wenn die Operation ausschliesslich ueber das **Zielrecht** autorisiert ist (kein Wurzelrecht, kein Administrator; siehe A1).
- Fuer eine Halterrolle ohne Konfiguration fuer den Objekttyp des Ziels gilt das heutige Verhalten (keine Begrenzung durch diese Rolle). "Konfiguriert mit leerer Menge" ist davon verschieden und erlaubt nichts.
- Erlaubt ist die Operation, wenn mindestens eine Halterrolle unbeschraenkt (unkonfiguriert) ist oder die Autoritaet **exakt** (nicht "enthalten in") in der Menge mindestens einer Halterrolle liegt.
- Die Obergrenze kommt **zusaetzlich** zu Freigabe je Typ (`allowedAuthorities`) und Eskalationspruefung.

**Durchsetzung bei Vergabe/Entzug**

- **S2-AC1 Vergabe innerhalb der Grenze (U, I, PG).** Given `grantable(Manager, Client) = {Inspector}`, Maria = Manager@C1. When sie `Inspector@C1` vergibt. Then erlaubt.
- **S2-AC2 Vergabe ausserhalb der Grenze (U, I, PG).** Given dieselbe Konfiguration. When Maria `Manager@C1` vergibt (obwohl `Manager` fuer `Client` freigegeben ist und Maria alle Rechte besitzt). Then wird verweigert (`PrivilegeEscalationException` oder verwandte Ausnahme, die als Verweigerung erkennbar ist; die Wahl der Klasse liegt beim Architect, sie ist eine `SecurityDomainException`); es entsteht keine Berechtigung.
- **S2-AC3 Entzug nur vergebbarer Autoritaeten (U, I, PG).** Given u1 hat `Inspector@C1` und u3 hat `Manager@C1`. When Maria `Inspector@C1` entzieht. Then erlaubt. When Maria die Berechtigung `Manager@C1` entzieht. Then verweigert, Berechtigung bleibt.
- **S2-AC4 Selbstentzug (U).** Given Maria hat `Manager@C1`. When Maria ihre eigene Manager-Berechtigung entzieht. Then verweigert (Manager nicht in der Menge).
- **S2-AC5 Exakter Vergleich (U).** Given `grantable(Manager, Client) = {Inspector}` und eine Rolle Senior, die Inspector enthaelt. When Maria Senior@C1 vergibt. Then verweigert (nicht per Enthaltensein erlaubt).
- **S2-AC6 Mehrere Halterrollen (U).** Given Maria hat auf C1 zwei Rollen mit je Vergaberecht und den Mengen {Inspector} bzw. {Auditor}. When sie Inspector bzw. Auditor vergibt. Then beide erlaubt; Manager verweigert (Vereinigung der Mengen).
- **S2-AC7 Halterrolle ohne das noetige Recht zaehlt nicht (U).** Given eine fuer (Viewer, Client) konfigurierte Menge {Inspector}, Viewer enthaelt kein `PERMISSION_GRANT`, Maria besitzt Vergaberecht auf C1 nur direkt (nicht ueber Rolle). When sie Inspector vergibt. Then gilt die Obergrenze von Viewer nicht als Erlaubnis und nicht als Begrenzung; es entscheiden die uebrigen Halterrollen, ohne Halterrolle das heutige Verhalten (S1) unter Beachtung von Freigabe je Typ und Eskalationspruefung (siehe A3).
- **S2-AC8 Unkonfiguriert = heutiges Verhalten (U, I).** Given fuer (Manager, Client) ist nichts konfiguriert. When Maria `Manager@C1` oder `Inspector@C1` vergibt (soweit Eskalation/Freigabe es erlauben). Then wie nach S1, ohne zusaetzliche Verweigerung. Dasselbe gilt fuer Objekttypen ohne Konfiguration.
- **S2-AC9 Leere Menge (U).** Given `grantable(Manager, Client) = {}` (explizit konfiguriert). When Maria irgendetwas vergibt oder entzieht. Then verweigert.
- **S2-AC10 Mandantengrenze bleibt (U).** Given Konfiguration wie AC1. When Maria `Inspector@C2` vergibt. Then verweigert wie S1, unabhaengig von der Menge.
- **S2-AC11 Administrator ausgenommen (U, I).** Given Admin und beliebige Konfiguration. When Admin `Manager@C1` vergibt/entzieht. Then erlaubt wie 1.0.0.
- **S2-AC12 Wurzelrecht-Inhaber ausgenommen (U, I, PG).** Given Walter (nur Wurzelrecht) und Konfiguration wie AC1. When er `Manager@C1` vergibt. Then erlaubt wie 1.0.0 (Abwaertskompatibilitaet; siehe A1).
- **S2-AC13 Freigabe je Typ bleibt wirksam (U).** Given `Inspector` in der Obergrenze, aber nicht fuer `Client` freigegeben. When Maria Inspector@C1 vergibt. Then `AuthorityNotAllowedForTypeException`; die Obergrenze ersetzt die Freigabe nicht.
- **S2-AC14 Idempotenz unter Obergrenze (U).** Given `Manager@C1` existiert fuer u3. When Maria `Manager@C1` "erneut vergibt". Then verweigert, nicht die bestehende View (kein Umgehen der Obergrenze ueber den "existiert schon"-Zweig).
- **S2-AC15 Anonym (U, I).** Given niemand angemeldet. When Vergabe/Entzug. Then `NotAuthenticatedException` vor jeder Obergrenzenauswertung (`UseCaseProtectionTest` gruen).

**Konfiguration (Lesen, Setzen, Entfernen)**

- **S2-AC16 Setzen (U, I, PG).** Given Admin. When er fuer Halterrolle Manager und Typ `Client` die Menge {Inspector} setzt. Then liefert die Leseabfrage genau diese Menge (Rolle lesbar mit Namen) und die Durchsetzung (AC1/AC2) wirkt sofort ohne Neustart.
- **S2-AC17 Ersetzen statt Ergaenzen (U).** Given Menge {Inspector}. When {Auditor} gesetzt wird. Then lautet die Menge {Auditor}.
- **S2-AC18 Entfernen der Konfiguration (U, I, PG).** Given eine konfigurierte Menge. When die Konfiguration fuer (Manager, Client) entfernt wird. Then ist sie wieder "nicht konfiguriert" (heutiges Verhalten, siehe AC8) - verschieden von der leeren Menge (AC9).
- **S2-AC19 Eingabepruefung (U).** Given Admin. When Halterrolle oder Autoritaet nicht existiert/geloescht ist, die Halterkennung keine Rolle ist (z. B. ein Einzelrecht), der Objekttyp leer ist oder Parameter `null` sind. Then `NotFoundException` bzw. `DomainInvariantException` bzw. `NullPointerException` mit klarer Meldung wie bei `setAllowedAuthorities`; es wird nichts gespeichert.
- **S2-AC20 Berechtigung der Konfiguration (U, I).** Given Maria (Nicht-Admin ohne Konfigurationsrecht). When sie die Konfiguration setzt, entfernt oder liest. Then `AccessDeniedException`; anonym `NotAuthenticatedException`. Die neuen Use-Case-Methoden haben je eine `SecurityAction` (`SECURITY_<AKTION>`), Zuordnung in `SecurityRights` (nur Administrator), Guard als erste Anweisung.
- **S2-AC21 Bestehende Installation bekommt die neuen Rechte (I, PG).** Given eine Datenbank/ein Seeder-Lauf vor dem Upgrade. When die neue Version startet. Then besitzt die Rolle `Security Administrator` die neuen Konfigurationsrechte ohne manuelle Schritte; Seeder bleibt idempotent.
- **S2-AC22 Geloeschte Rollen (U, PG).** Given Rolle Inspector ist in einer Menge enthalten und wird danach geloescht. When die Konfiguration gelesen oder die Obergrenze ausgewertet wird. Then erscheint die geloeschte Rolle nicht in der Lesesicht und ermoeglicht keine Vergabe; eine geloeschte Halterrolle begrenzt/erlaubt nichts mehr. Dasselbe fuer geloeschte Einzelrechte.

**Persistenz, Migration Schema 5 -> 6 (PostgreSQL)**

- **S2-AC23 Dauerhaft (PG).** Given gesetzte Konfiguration. When die Anwendung bzw. Assembly neu gestartet wird. Then ist die Konfiguration unveraendert vorhanden; InMemory und PostgreSQL liefern identische Ergebnisse fuer AC1 bis AC18.
- **S2-AC24 Migration von Schema 5 (PG).** Given eine PostgreSQL-Datenbank mit `SCHEMA_VERSION` 5 und Bestandsdaten (Benutzer, Gruppen, Rollen, Berechtigungen, Freigaben, Audit-Ereignisse, CLI-Sitzungen, Login-Sperren). When die neue Version startet. Then wird automatisch auf Version 6 migriert, alle Bestandsdaten sind unveraendert, die Konfiguration ist leer und das Verhalten identisch zu 1.0.0 (AC8).
- **S2-AC25 Migration ist gesichert (PG).** Then laeuft sie unter dem vorhandenen Advisory-Lock (zwei gleichzeitig startende Instanzen migrieren hoechstens einmal, keine Teilzustaende), wiederholter Start auf Version 6 aendert nichts, und die Schema-Validierung akzeptiert Version 6.
- **S2-AC26 Neue Datenbank = migrierte Datenbank (PG).** Given eine frisch angelegte und eine von 5 auf 6 migrierte Datenbank. Then sind Tabellen/Spalten/Schluessel gleich (die Schema-Validierung besteht fuer beide) und die Migrationskette 1 bis 5 -> 6 funktioniert.
- **S2-AC27 Unbekannte Zukunftsversion (PG).** Given Schema 7. When die Bibliothek 1.1.0 startet. Then klare Ablehnung ("supported: 1-6"), keine Veraenderung.
- **S2-AC28 Wiederherstellung (PG, Restore-Rehearsal).** Given ein Backup einer Version-5-Datenbank. When es zurueckgespielt und die neue Version gestartet wird. Then ist das Ergebnis wie AC24; ein Backup einer Version-6-Datenbank enthaelt die Konfiguration. Der Restore-Gate laeuft weiter gruen.
- **S2-AC29 Atomaritaet (PG).** Given Fehler waehrend `setGrantableAuthorities`. Then bleibt die vorherige Konfiguration erhalten (kein halbes Ersetzen).

## Scope IN / OUT

**IN:** Domain-Regel Obergrenze; Konfigurations-Use-Cases (setzen, entfernen, lesen) inkl. neuer `SecurityAction`s und Zuordnung zur Administratorrolle; neuer Port mit InMemory- und PostgreSQL-Adapter; Schema-Version 6 samt Migration, Validierung, Restore-Gate; Verdrahtung in `SecurityAssembly`; `UseCaseProtectionTest`-Erweiterung.

**OUT:** Audit-Erfolgsereignis (S3, teilt Migration 6); Lesen je Ziel (S6); Konfiguration ueber `SecurityConfig`/Umgebung/Datei (Annahme A4); CLI-Befehle und Web-Admin-Masken zur Pflege (separater Auftrag); Obergrenze je Akteur statt je Rolle; Obergrenze fuer Rechteaenderungen an Rollen/Gruppen.

## Abhaengigkeiten, Randbedingungen, offene Fragen

- Abhaengigkeit: **S1** (Pruefung fuer zielbezogene Autorisierung). S3 und S2 teilen **Schema-Version 6**: S2 fuehrt die Version ein; falls S3 Audit-Spalten braucht, kommen sie in dieselbe Migration (siehe README).
- Randbedingungen: Dogfooding (neue Use-Case-Methoden mit `SecurityAction`, Guard zuerst); keine Rechteausweitung (Obergrenze nur zusaetzlich, nie als Ersatz der Eskalationspruefung); letzter Admin unveraendert; neue Persistenz nur hinter einem `*Port`; keine neue Runtime-Dependency; oeffentliche Records/Ports abwaertskompatibel (nur Erweiterungen, keine Aenderung bestehender Komponenten; `SecurityUseCase` erhaelt neue Methoden, siehe Q3).
- **Annahme A1:** Wurzelrecht-Inhaber (nicht Administrator) sind von der Obergrenze ausgenommen, weil sie sonst bei konfiguriertem Typ ohne Zielrolle alles verlieren wuerden und Kompatibilitaet bricht. Nur die zielbezogene Autorisierung wird begrenzt. (PO-Entscheidung; im Zweifel `@strategist` informieren.)
- **Annahme A2:** "Nicht konfiguriert" gilt je Paar (Halterrolle, Objekttyp); eine unkonfigurierte Halterrolle begrenzt nicht (Fail-open nach Anfragetext "nicht konfiguriert = heutiges Verhalten"). Eine leere Menge ist ausdruecklich konfigurierte Sperre.
- **Annahme A3:** Hat der Akteur das Vergaberecht nur direkt (ohne Halterrolle), greift keine Obergrenze; Schutz bieten Freigabe je Typ und Eskalationspruefung. Alternative (fail-closed bei jedem konfigurierten Typ) ist moeglich, bricht aber Kompatibilitaet - Entscheidung bei Bedarf.
- **Annahme A4:** Konfiguration erfolgt zur Laufzeit ueber Use Cases (wie `setAllowedAuthorities`), nicht deklarativ in `SecurityConfig`.
- **Annahme A5:** Verschachtelte Rollen zaehlen als Halterrollen, sofern sie das noetige Recht transitiv enthalten.
- **Q1 (Architect):** Ausnahmeklasse fuer Obergrenzenverletzung (Vorschlag: Unterklasse von `PrivilegeEscalationException`, damit bestehende Konsumenten sie als Verweigerung behandeln).
- **Q2 (Architect):** Schluessel der Konfiguration (Rolle als `AuthorityId`, Typ als `typeId`), Loeschverhalten (kaskadierend oder lesefilternd, siehe AC22), Detailschema der Migration.
- **Q3 (Architect):** Neue Methoden in `SecurityUseCase` sind fuer externe Implementierer/Mocks des Interface quellinkompatibel; fuer Minor akzeptabel, wenn das Interface nicht zur Fremdimplementierung vorgesehen ist - bitte bestaetigen und im Release-Hinweis nennen.

## Hinweise

- **Architektur:** Obergrenzen-Auswertung als Domain-Regel in `SecurityAccessPolicy` oder eigener Policy, Daten ueber neuen Port; Migration in `PostgresSecurityStore.migrateSchema`, `SCHEMA_VERSION = 6`, Spalten-/Typ-Validierung ergaenzen.
- **Sicherheit:** Fail-open bei Unkonfiguration ist bewusst und dokumentiert; Obergrenze darf nie Administrator- oder Wurzelpfad verengen; Konfigurationsrecht nur fuer Administratoren; keine sensiblen Daten im Audit.
- **UX:** entfaellt. **Tests:** PostgreSQL-Tests nur gegen die getrennte Compose-Instanz (Port 55433); CI startet keine Dienste.
- **Release:** Minor (1.1.0); Migration automatisch und nicht rueckwaerts: Rollback auf 1.0.0 mit Schema 6 ist nicht unterstuetzt (im Release-Hinweis nennen).
