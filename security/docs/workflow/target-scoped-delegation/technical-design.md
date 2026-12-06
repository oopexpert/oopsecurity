# Technisches Design: Zielobjektbezogene Delegation (`security` 1.1.0)

Basis: `request.md`, `stories/README.md`, S1 bis S6, Quellen unter `security/src/main` (Stand 1.0.0). Nur Design, kein Code. Verbindlich fuer die Implementierung; Abweichungen nur ueber Rueckfrage an den Architect.

## 1. Bestaetigung der Annahmen A-1 bis A-10

| Nr | Entscheidung |
|---|---|
| A-1 | Bestaetigt (ein Minor `1.1.0`, S6 zuletzt). Hinweis: neue abstrakte Methoden in `SecurityUseCase` sind streng genommen SemVer-brechend fuer Fremdimplementierer, siehe E-12. |
| A-2 | Bestaetigt, praezisiert: *Halterrolle* = `Role` aus `effectiveRights(permission.authority)` einer Berechtigung des Akteurs (direkt/Gruppe/verschachtelt) **auf dem Ziel**, deren `effectiveRights` ein Recht mit dem Namen der Operation (`SECURITY_PERMISSION_GRANT` bzw. `..._REVOKE`) enthalten. Vergleich exakt ueber `AuthorityId`. |
| A-3 | Bestaetigt. Die Obergrenze gilt nur auf dem Zielrecht-Pfad (Scope `TARGET`) und wird fuer Administratoren auch dort uebersprungen. |
| A-4 | Bestaetigt (fail-open je (Halterrolle, Typ)), Praezisierung: Besitzt der Akteur das Recht **zusaetzlich direkt** (Berechtigung, deren Authority ein Nicht-Rollen-`Right` ist), gilt das als unbeschraenkte Halterschaft (Vereinigung wie S2-AC6). Risiken siehe R-1. |
| A-5 | Bestaetigt. Konfiguration nur zur Laufzeit, nur auf der **Wurzel** geschuetzt (nie zielbezogen), drei Aktionen (E-6). |
| A-6 | Bestaetigt, mit Folge: S3 braucht die Spalte `details`, also bleibt die Abhaengigkeit S3 -> S2 (gemeinsamer Migrationsschritt 5 -> 6, E-7). |
| A-7 | Bestaetigt. Scope `TARGET`: einheitlich `AccessDeniedException`; Scope `ROOT` (Wurzelrecht): `NotFoundException` wie 1.0.0. |
| A-8 | Bestaetigt, siehe Pruefreihenfolge (Abschnitt 2): auf `TARGET` laeuft "existiert schon" erst nach Freigabe, Obergrenze und Eskalationspruefung. |
| A-9 | Bestaetigt: genau ein `SUCCESS`-Ereignis je tatsaechlicher Mutation, keines fuer Idempotenz, Fehlschlag oder Kaskade. |
| A-10 | Bestaetigt. Umsetzung: Der Seeder schreibt nur, wenn die Administratorrolle fehlt (E-8). |

## 2. Verbindliche Entscheidungen zu den offenen Fragen

### E-1 Zugriffsmodell und Pruefreihenfolge (Frage 1, 2)
Zwei Scopes. `ROOT` = Akteur besitzt die Aktion auf der Wurzel (heutiger Pfad, unveraendert inkl. Audit und Ausnahmen). `TARGET` = kein Wurzelrecht, aber das Recht auf dem konkreten Ziel. `ROOT` hat Vorrang (Obergrenze entfaellt, A-3).

Neue `AccessGuard`-Methoden (additiv, Konstruktor unveraendert):
- `void requireOnTarget(SecurityAction action, SecuredObjectId rootTarget, SecuredObjectId target)` und Ueberladung mit `Predicate<SecuredObjectId> targetExists`: erlaubt nur, wenn `target != null`, die Aktion **exakt auf `target`** besessen wird und (falls angegeben) das Ziel existiert. Schreibt **genau ein** Entscheidungsereignis (`ALLOWED`/`DENIED`) und wirft sonst `AccessDeniedException`. Das Praedikat wird erst nach positiver Rechtepruefung aufgerufen (kein Resolver-Aufruf fuer Unberechtigte).
- `Set<SecuredObjectId> permittedTargets(SecurityAction action)`: stille Abfrage (kein Ereignis, wie `isPermitted`) aller Ziele, auf denen der Akteur die Aktion besitzt (fuer S6).

Handler-Muster (vorhandene Guard-Methoden bleiben fuer `ROOT` unveraendert; dadurch bleiben die Bestandstests mit `doThrow(...).when(h.guard).require(...)` gruen, weil der Harness-Guard `isPermitted(...) = true` liefert):

```
grantPermission:                                  revokePermission:
 1 guard.authenticateFor(GRANT, root)              1 guard.authenticateFor(REVOKE, root)
 2 rootRight = guard.isPermitted(GRANT, root)      2 requireNonNull(permissionId)
   rootRight ? guard.require(GRANT, root)          3 rootRight = guard.isPermitted(REVOKE, root)
             : guard.requireOnTarget(GRANT, root,    rootRight ? guard.require(REVOKE, root); requirePermission() (NotFound)
                  target, resolver-exists)             : found = permissionRepository.findById(id);
 3 requireSubject / requireAuthority (NotFound)           guard.requireOnTarget(REVOKE, root,
 4 requireNonNull(target); resolve (NotFound,                found.map(getTarget).orElse(null));
   nur ROOT erreichbar)                                   permission = found.orElseThrow()
 5 allowedAuthorities-Pruefung                      4 [TARGET] Obergrenze (PERMISSION_REVOKE)
   (AuthorityNotAllowedForTypeException)            5 assertNoEscalation
 6 [TARGET] Obergrenze (PERMISSION_GRANT)           6 assertCanRevoke (letzter Admin, beide Scopes)
 7 ROOT: existing -> View, dann assertNoEscalation  7 delete; SUCCESS-Ereignis (S3)
   TARGET: assertNoEscalation, dann existing -> View
 8 save; SUCCESS-Ereignis (S3)
```
- **Anonym zuerst:** `authenticateFor` ist die erste Anweisung (Muster wie `addMember`/`removeMember`), wirft `NotAuthenticatedException`/`PasswordChangeRequiredException` und schreibt `DENIED` ohne Principal mit Ziel Wurzel, bevor Command-Inhalte, Repositories oder Obergrenze beruehrt werden. `UseCaseProtectionTest` bleibt ohne Aenderung gruen (Commands mit `null`-Komponenten; `revokePermission(new PermissionId(1))`).
- **Kein Existenz-Orakel:** Fuer `TARGET` liefert Schritt 2/3 genau eine Ausnahme `AccessDeniedException` fuer: kein Recht, fremdes Ziel, Ziel `null`, nicht existierendes Ziel, Wurzelziel, unbekannte `PermissionId`, fremde Berechtigung. Die Unterscheidung erfolgt nur im Audit (siehe E-2). Beim Entzug wird die Berechtigung vor der Entscheidung geladen; das ist von aussen nicht beobachtbar (gleiche Ausnahme, kein Inhalt in der Meldung).
- **Ausnahmeklassen:** Zugriff/Existenz/Fremdziel `AccessDeniedException`; Benutzer/Autoritaet unbekannt `NotFoundException` (auch fuer `TARGET`, S1-AC18); nicht freigegeben `AuthorityNotAllowedForTypeException`; Obergrenze und Eskalation `PrivilegeEscalationException` (Obergrenze ueber neue statische Fabrik `PrivilegeEscalationException.exceedsGrantCeiling(authorityName)`, eigene deutsche Meldung, **gleiche Klasse**, weil Konsumenten wie `web-admin` sie bereits auf 403 abbilden; keine Aufhebung von `final`); letzter Admin `LastAdminRightRevokeException`.
- Reihenfolge Freigabe -> Obergrenze -> Eskalation: bei freigegebener, aber ausserhalb der Grenze liegender Administratorrolle ergibt sich `PrivilegeEscalationException` (S1-AC8 erfuellt).

### E-2 Audit-Ziel bei `DENIED` (S1-Q1)
Das Entscheidungsereignis traegt das **gepruefte Ziel**: `ROOT` -> Wurzel (unveraendert, `ALLOWED`); `TARGET` -> angefragtes Ziel (bei `ALLOWED` und `DENIED`); Ziel unbekannt/`null`/anonym -> Wurzel. Auswirkung auf Auswerter: neue `DENIED`-Ereignisse fuer `PERMISSION_GRANT/REVOKE/READ` koennen ein Nicht-Wurzel-Ziel tragen; im Release-Hinweis nennen. Gefilterte Listenabfragen (`getPermissions`) schreiben wie alle gefilterten Lesezugriffe kein `ALLOWED`; nur die Verweigerung wird als `DENIED` (Wurzel) protokolliert.

### E-3 Gruppen als Ziel (S1-Q2)
Ja, ohne Sonderregel: das Zielrecht gilt exakt je `SecuredObjectId` (auch `Group`). Der Typ `Group` hat standardmaessig keine Freigabe (`allowedAuthorities` leer), Vergabe auf Gruppen scheitert also mit `AuthorityNotAllowedForTypeException`, solange kein Administrator freigibt. `assertNoEscalationForMembership` und die Guard-Regeln von `addMember`/`removeMember` bleiben unveraendert.

### E-4 Obergrenze: Domain-Regel (S2)
`SecurityAccessPolicy.assertWithinGrantCeiling(principal, action, authority, target, rootTarget, Map<RoleId, Set<AuthorityId>> configuredByHolder, permissions, groups)` (rein, ohne Port):
1. Administrator -> erlaubt.
2. Sammle ueber alle Berechtigungen des Akteurs (effektive Subjekte) auf **genau diesem Ziel**: Ist die `Authority` ein Nicht-Rollen-Recht mit passendem Rechtenamen -> *unbeschraenkt* (A-4). Sonst jede `Role` aus `effectiveRights(authority)` (nicht geloescht), deren `effectiveRights` den Rechtenamen der Operation enthalten, ist Halterrolle.
3. Keine Halterrolle und nicht unbeschraenkt -> erlaubt (nur direkt; Schutz bleibt Freigabe + Eskalation).
4. Fuer jede Halterrolle: kein Eintrag in `configuredByHolder` -> erlaubt (unbeschraenkt); Eintrag enthaelt `authority.getAuthorityId()` exakt -> erlaubt.
5. Sonst `PrivilegeEscalationException.exceedsGrantCeiling(...)`.
Verwendet fuer Vergabe (`PERMISSION_GRANT`) und Entzug (`PERMISSION_REVOKE`, Authority der zu loeschenden Berechtigung); nur im Scope `TARGET`.

### E-5 Port und Datenhaltung der Obergrenze (S2-Q2)
Neuer Port `ports.outbound.GrantableAuthoritiesPort` (keine Aenderung an `AllowedAuthoritiesPort`):
```
Map<RoleId, Set<AuthorityId>> findGrantableAuthorities(String typeId); // nur konfigurierte Halter; leere Menge = Sperre
void setGrantableAuthorities(RoleId holderRoleId, String typeId, Set<AuthorityId> authorityIds); // ersetzt atomar
void clearGrantableAuthorities(RoleId holderRoleId, String typeId);     // "nicht konfiguriert"
```
- **InMemory:** `InMemoryGrantableAuthorities(InMemorySecurityDatabase)`; neue Map `grantableAuthorities` (Schluessel package-private `record GrantableKey(long roleId, String typeId)`) in `InMemorySecurityDatabase`, **inklusive `Snapshot`/`restore`** (Rollback in `InMemoryUnitOfWork`, S2-AC29).
- **PostgreSQL (Schema 6):** zwei Tabellen, weil "leere Menge" von "nicht konfiguriert" unterscheidbar sein muss:
  - `sec_grantable_holders(role_id BIGINT, target_type VARCHAR(512), PRIMARY KEY (role_id, target_type))`
  - `sec_grantable_authorities(role_id BIGINT, target_type VARCHAR(512), authority_type VARCHAR(16), authority_id BIGINT, PRIMARY KEY (role_id, target_type, authority_type, authority_id), FOREIGN KEY (role_id, target_type) REFERENCES sec_grantable_holders ON DELETE CASCADE)`
  - Alle Spalten `NOT NULL` (die Validierung lehnt nullable Spalten ab). `findGrantableAuthorities` per `LEFT JOIN`. `set...` laeuft in `execute(...)` (tritt der Service-Transaktion bei, atomar auch bei direktem Aufruf): Header upsert, Mitglieder loeschen, einfuegen. Schlaegt etwas fehl, bleibt die alte Menge (S2-AC29).
- **Loeschverhalten:** Rollen und Rechte werden nur *weich* geloescht (`markDeleted`), deshalb **kein Kaskadieren, sondern lesefilternd**: `RightHierarchyResolver` ignoriert geloeschte Rollen (Halterrolle wirkungslos), die vergebene Autoritaet muss aktiv sein (`requireAuthority`), `getGrantableAuthorities` filtert geloeschte Halter/Autoritaeten wie `getAllowedAuthorities`. Verwaiste Zeilen sind absichtlich harmlos (analog `sec_allowed_authorities`). Typen sind keine Entitaeten; Austragen eines Objekts beruehrt die Typ-Konfiguration nicht.

### E-6 Neue Aktionen, Use Cases, Commands, Views, CLI (S2)
- `SecurityAction` (am Ende des Enums angehaengt, Ordinale stabil): `GRANTABLE_AUTHORITIES_READ`, `GRANTABLE_AUTHORITIES_SET`, `GRANTABLE_AUTHORITIES_CLEAR`. Rechte `SECURITY_GRANTABLE_AUTHORITIES_READ|SET|CLEAR`. In `SecurityRights` **keine** Aenderung noetig: `administratorDirectActions()` ist "alle ausser den vier Gruppen-/Lese-Ausnahmen" und enthaelt die neuen Aktionen automatisch; nicht in `GroupMaintainer`.
- Seeder: `systemRightNames()` -> `ensureRight` und `addIfMissing(admin, ...)` laufen bei **jedem** Start, damit erhalten auch Bestandsinstallationen die Rechte ohne Migrationsschritt (S2-AC21). Keine Seeder-Aenderung fuer S2.
- `SecurityUseCase` (alle mit Guard als erster Anweisung, `guard.require(<Aktion>, rootTarget)`, nur Wurzel):
  - `List<GrantableAuthoritiesView> getGrantableAuthorities(String typeId)` (READ; leere Liste = nichts konfiguriert)
  - `void setGrantableAuthorities(SetGrantableAuthoritiesCommand command)` (SET)
  - `void clearGrantableAuthorities(ClearGrantableAuthoritiesCommand command)` (CLEAR; getrennt, weil Entfernen die Delegation lockert)
- Commands (keine Pruefung im kanonischen Konstruktor, `Set.copyOf` nur bei `!= null`, damit `UseCaseProtectionTest.dummy` per Record-Fallback greift): `SetGrantableAuthoritiesCommand(RoleId holderRoleId, String typeId, Set<AuthorityId> authorityIds)`, `ClearGrantableAuthoritiesCommand(RoleId holderRoleId, String typeId)`. Typisiertes `RoleId` statt `AuthorityId`: Der Fall "Halter ist ein Einzelrecht" (S2-AC19) entfaellt durch den Typ; PO bitte zur Kenntnis nehmen. Weitere Eingabepruefung wie `setAllowedAuthorities` (Typ nicht leer, Halterrolle und Autoritaeten existieren aktiv, sonst `NotFoundException`/`DomainInvariantException`).
- View: `GrantableAuthoritiesView(RoleId holderRoleId, String holderRoleName, String typeId, List<AllowedAuthorityView> authorities)` (sortiert nach Name, geloeschte gefiltert).
- Erfolgsereignisse `SUCCESS` fuer SET/CLEAR nach dem Muster von `setAllowedAuthorities` (Ziel = `typeId`).
- CLI (empfohlen, laut S2 "OUT", PO-Entscheid): `grantable-authorities <typeId> [list]`, `grantable-authorities <typeId> set <roleId> [right|role <authorityId> ...]` (ohne Paare = leere Sperre), `grantable-authorities <typeId> clear <roleId>`; Hilfetext und Befehlsliste in `SecurityCli` ergaenzen.
- `SecurityApplicationService`/`SecurityAssembly`/`ServiceHarness`/`SecurityIntegrationTest` (Zeile ~355) erhalten den zusaetzlichen Konstruktorparameter `GrantableAuthoritiesPort` (kein Ueberlade-Konstruktor: ein still unbegrenzter Service waere fail-open).

### E-7 Audit-Zusatzinformation und Migration 6 (S3-Q1, S2/S3)
- `AuditEvent` bekommt eine **sechste Komponente `String details`** (am Ende) und behaelt einen **expliziten 5-Argument-Konstruktor** (`details = ""`); der kanonische Konstruktor normalisiert `null` zu `""`. Zugriffsmethoden und `Outcome` unveraendert; Quell- **und** Binaerkompatibel fuer `new AuditEvent(5 Args)` und Lesezugriff; `equals` beruecksichtigt `details` (alte Ereignisse bleiben gleich, da `""`). Java 17 kennt keine Record-Patterns, daher kein Dekonstruktionsbruch.
- Format: domain-Helfer `AuditDetails.of(String... keyValue)` rendert `key=value; key=value` mit Escaping (`\`, `;`, `=`, Steuerzeichen). Inhalt Grant/Revoke: `subject=USER#7 alice; authority=ROLE#3 Inspector`; das Ziel steht weiter in `target` (`Typ#Id`), der Akteur in `principal`. Keine Passwoerter/Hashes/Tokens.
- `SystemLoggerAudit`: Logzeile und JSON erhalten `details` **nur, wenn nicht leer** (bestehende Ausgaben fuer alte Ereignisse unveraendert, S3-AC8/AC11).
- PostgreSQL: `ALTER TABLE sec_audit_events ADD COLUMN details VARCHAR(2048) NOT NULL DEFAULT ''` (Bestandszeilen -> `''`), `insertAuditEvent` schreibt `bounded(details, 2048)`.
- **Schema-Version 6, ein Migrationsschritt 5 -> 6** (`SCHEMA_VERSION = 6`, `migrateSchema` Obergrenze `fromVersion > 5`, neuer Block `fromVersion == 5`: beide Grantable-Tabellen + `ALTER`). Validierung: `SCHEMA_COLUMNS/_TYPES/_PRIMARY_KEYS` um die zwei Tabellen und `details` erweitern; die versionsabhaengigen Sichten `schemaColumns/-ColumnTypes/-PrimaryKeys(version)` muessen fuer `version < 6` beide Tabellen **und** die Spalte `details` ausblenden (sonst lehnt `validateColumnDefinitions` die Version 5 ab). Frische Datenbank = migrierte Datenbank (`createInitialSchema` legt alles an, Version 6). Advisory-Lock, `readSchemaVersion` und die Ablehnung von Version 7 ("supported: 1-6") bleiben unveraendert. Die Version 6 wird erst mit dem Release 1.1.0 ausgeliefert; S2 und S3 duerfen den Schritt auf dem Feature-Branch gemeinsam erweitern, aber nie als getrennte Versionen.

### E-8 Seeder-Zusammenfuehrung (S4)
`SecuritySeeder`: `current = allowedAuthorities.findAllowedAuthorities(rootType)`; nur wenn `admin.getAuthorityId()` fehlt, `setAllowedAuthorities(rootType, current + admin)` (`LinkedHashSet`, nie entfernen, verwaiste Eintraege bleiben). Port und Konstruktor unveraendert. Atomaritaet (S4-Q1): Lesen/Schreiben laeuft in der Seeder-Transaktion; da im Normalfall gar nicht geschrieben wird, entsteht ein Verlustfenster hoechstens beim ersten Start/Upgrade zweier gleichzeitiger Instanzen (bekannte Grenze, R-5).

### E-9 Postgres `NotFoundException` (S5)
Einzige Stelle: `PostgresSecurityStore.register(...)` (`"Business object is not available"`, `IllegalArgumentException`). Ersetzen durch `new NotFoundException("BusinessObject", id)` (identisch zu `SecuredObjectResolverRouter`). Die Aufloesung liegt vor dem `INSERT`, daher keine Teilzustaende; Guard und `SecuredObjectAlreadyRegisteredException`-Pfad unveraendert (Handler prueft `resolve(...).isPresent()` vor `register`). Die uebrigen `IllegalArgumentException` im Adapter (`Unsupported subject/authority type`, `Unknown sequence`, `Unsupported table`, `lifetime`) sind Programmierfehler und bleiben.

### E-10 Zielbezogenes Lesen (S6; Frage 5)
- `getUsersWithAuthority(authority, target)`: `authenticateFor` zuerst; Wurzelrecht -> `guard.require(READ, root)` wie 1.0.0, sonst `guard.requireOnTarget(READ, root, target, resolver-exists)`; danach unveraendert. Fehlende Autoritaet: `NotFoundException` erst nach erfolgter Zugriffspruefung.
- `getPermission(subject, authority, target)`: eigenes Subjekt wie bisher; fremd: Wurzelrecht wie bisher, sonst `requireOnTarget` auf `target`. Im Scope `TARGET` liefert ein unbekanntes Subjekt `Optional.empty()` (statt `NotFoundException`, S6-Q2); fehlende Autoritaet `NotFoundException` (S6-AC10).
- `getPermissions(subject)`: eigenes Subjekt wie bisher; fremd: Wurzelrecht wie bisher; sonst `readable = guard.permittedTargets(PERMISSION_READ)`; leer -> `guard.require(READ, root)` (schreibt `DENIED`, wirft `AccessDeniedException`, S6-AC5), sonst Ergebnis = Berechtigungen des Subjekts mit Ziel in `readable` (nicht geloeschte Autoritaeten). Im Scope `TARGET` ergibt ein unbekanntes Subjekt eine **leere Liste** (kein Orakel fuer Benutzer-IDs, S6-Q2). "Leserecht irgendwo" wird aus den eigenen Berechtigungen des Akteurs abgeleitet, ohne Zugriff auf fremde Existenzdaten (S6-Q1).
- `getEffectivePermissions`, `hasPermission`, `getPermittedSecuredObjects` behalten `requireReadAccessTo` (eigenes Subjekt oder Wurzelrecht), keine Codeaenderung (S6-AC13). `getPermittedSecuredObjects` aendert sich nur datenbedingt: durch zielbezogene Vergabe entstehen Berechtigungen, die dort wie jede andere sichtbar werden.
- Neue Policy-Methode `SecurityAccessPolicy.permittedTargets(principal, action, permissions, groups)`.

### E-11 Invarianten
- **Dogfooding:** jede neue Methode hat `SecurityAction`, Guard zuerst; keine offene Methode kommt hinzu. Die Rollen-, Rechte-, Gruppen- und Mitgliedschaftsverwaltung bleibt auf der Wurzel bzw. Gruppenobjekt geschuetzt (unveraendert).
- **Keine Rechteausweitung:** `assertNoEscalation` laeuft im Scope `TARGET` immer und gegen das Zielobjekt; Obergrenze ist nur eine zusaetzliche Verengung.
- **Letzter Admin:** `assertCanRevoke` auf beiden Scopes; `TARGET` kann nie Wurzelberechtigungen veraendern (Wurzelziel -> `ROOT`-Recht noetig).
- **Ports and Adapters:** Policy in `domain`, Port in `ports.outbound`, Verdrahtung nur in `SecurityAssembly`, Adapter importieren nach innen; keine Runtime-Dependency, Java 17.

### E-12 Quellkompatibilitaet
| Artefakt | Entscheidung |
|---|---|
| `SecurityUseCase` | Drei neue **abstrakte** Methoden (keine `default` mit `UnsupportedOperationException`: ein Decorator ohne Weiterleitung soll beim Kompilieren auffallen statt zur Laufzeit Delegations-Konfiguration zu verlieren). Quellinkompatibel nur fuer Fremdimplementierer/Testdoubles; im Release-Hinweis nennen. `web-admin` konsumiert nur (Version-Pin separat). |
| `AuditEvent` | additiv (E-7), quell- und binaerkompatibel. |
| `AuditPort`, `AllowedAuthoritiesPort`, `UnitOfWorkPort`, `AuditEventListener` | unveraendert. |
| `GrantableAuthoritiesPort` | neu, daher kein Bruch. |
| `AccessGuard`, `SecurityAccessPolicy`, `PrivilegeEscalationException` | nur additive Methoden. |
| `SecurityApplicationService`-Konstruktor | +1 Parameter; unterstuetzter Weg ist `SecurityAssembly.create(...)`. |
| `SecurityAction` | +3 Konstanten am Ende. |
| `SecuritySeeder`, `SecurityCli`-Basisbefehle, `GrantPermissionCommand`, Views | unveraendert (CLI `grant ... [targetId targetType]` kann bereits Ziele). |

## 3. Sicherheitsanalyse: Rolle-aus-Rolle-Eskalation und Umgehung der Obergrenze

| Nr | Vektor (Akteur Maria = `Manager@C1`, Obergrenze `{Inspector}`) | Ergebnis |
|---|---|---|
| V1 | `createRole`, `renameRole`, `addRightToRole`, `removeRightFromRole` (Rolle `Inspector`/`Manager` aendern) | Geschuetzt ueber `guard.require(ROLE_*, rootTarget)` in `RightAndRoleHandler`, unveraendert; ein Zielrecht auf C1 zaehlt dort nicht. Verweigert. Regressionstest Pflicht (auch wenn `Manager` die `ROLE_RIGHT_*`-Rechte enthielte). |
| V2 | Rolle in Rolle verschachteln (`addRightToRole(Manager, X)` / Wrapper-Rolle `Senior = {Manager, ...}`) | Maria nicht moeglich (V1). Legt ein Wurzel-Berechtigter eine Wrapper-Rolle an, wird diese Halterrolle **unkonfiguriert und damit unbeschraenkt** -> Konfigurationsrisiko R-1, kein Angriff durch Maria. |
| V3 | `removeRightFromRole(Manager, PERMISSION_GRANT)` oder Selbstentzug per `revokePermission(Manager@C1)` | Rollenaenderung: V1. Selbstentzug: Obergrenze verweigert (S2-AC4). Letzter Admin: `assertAdministratorRemains` unveraendert. |
| V4 | Gruppenmitgliedschaft (`addMember` in Gruppe G, die `Manager@C1` traegt) | `addMember` verlangt `GROUP_MEMBER_ADD` auf G oder Administrator (unveraendert); `assertNoEscalationForMembership` prueft nur "selbst besessen". Die Obergrenze erfasst Mitgliedschaften **nicht**: Hat ein Administrator Maria `GROUP_MEMBER_ADD@G` gegeben und traegt G `Manager@C1`, kann sie Manager weiterreichen. Nicht Teil dieser Lieferung (S2-OUT), Restrisiko R-2. |
| V5 | Gruppe als Subjekt (`grant(G, Inspector, C1)`) | Obergrenze prueft die Autoritaet, nicht das Subjekt; Mitglieder erhalten nur `Inspector`. Erlaubt, kein Gewinn. |
| V6 | Gruppe als Ziel (`Manager@G`) | E-3: Freigabe fuer `Group` leer -> `AuthorityNotAllowedForTypeException`. |
| V7 | Ziel = Wurzel, anderes Objekt, anderer Mandant | `requireOnTarget` exakt auf Ziel; Wurzelziel verlangt das Wurzelrecht; keine Vererbung (S1-AC7, AC10). |
| V8 | Direktes `PERMISSION_GRANT`-Einzelrecht oder Zweitrolle ohne Konfiguration | per Entwurf unbeschraenkt (A-4, Vereinigung). Konfigurationsrisiko R-1. |
| V9 | "Existiert schon"-Zweig, um Obergrenze/Eskalation zu umgehen | Auf `TARGET` erst nach beiden Pruefungen (A-8). |
| V10 | Eigenvergabe `Manager@C1` an sich/Dritte | Obergrenze verweigert; Eskalation allein haette es erlaubt (Maria besitzt alle Rechte). |
| V11 | Konfigurationsaenderung durch Maria | Nur Wurzel-Rechte `GRANTABLE_AUTHORITIES_*`, standardmaessig nur Administrator. |

Fazit: Ein Manager kann sich bei korrekter Konfiguration ueber Rollen- und Rechteverwaltung (V1-V3) nicht an der Obergrenze vorbeischleusen, weil diese Aktionen ausschliesslich auf der Wurzel autorisiert werden. Offen bleiben V4 und V8 (Konfigurationsabhaengigkeit).

## 4. Arbeitspakete (Abhaengigkeitsreihenfolge)

Legende Konflikte: Pakete mit gleicher **Datei-Kennung** (K1..K7) nicht parallel bearbeiten.
K1 `PermissionAndSecuredObjectHandler` / `SecurityIntegrationTest`; K2 `AccessGuard` + `AccessGuardTest`; K3 `SecurityAccessPolicy` + `SecurityAccessPolicyTest`; K4 `PostgresSecurityStore` + `PostgresSecurityIntegrationTest`; K5 `SecurityApplicationService`, `SecurityUseCase`, `ServiceHarness`; K6 `SecurityApplicationServiceAccessTest`/`...PermissionTest`; K7 `AuditEvent`/`SystemLoggerAudit`.

| WP | Story | Inhalt / Dateien | Konflikt | Abh. |
|---|---|---|---|---|
| WP1 | S1 | `AccessGuard.requireOnTarget` (+Ueberladung), Tests in `AccessGuardTest` (ein Ereignis, Ziel bei `DENIED`, Praedikat nur nach positivem Recht, anonym) | K2 | - |
| WP2 | S1 | `PermissionAndSecuredObjectHandler.grantPermission/revokePermission` gemaess E-1 (ohne Obergrenze, ohne `SUCCESS`); Tests: `SecurityApplicationServiceAccessTest` (neue Faelle, TARGET-Scope per Harness `guard.isPermitted(..)=false`), `SecurityApplicationServicePermissionTest`, `SecurityIntegrationTest` Matrix Maria/Walter/Admin/Anonym (AC1-AC21), Regression Austragen/Loeschen | K1, K6 | WP1 |
| WP3 | S2 | Domain: `PrivilegeEscalationException.exceedsGrantCeiling`, `SecurityAccessPolicy.assertWithinGrantCeiling`; `SecurityAccessPolicyTest` (AC1-AC9, AC13, Halter direkt/Rolle/Gruppe/verschachtelt, geloeschte Rolle, Admin) | K3 | - (parallel zu WP1/2) |
| WP4 | S2 | Neue Dateien: `ports/outbound/GrantableAuthoritiesPort`, `adapters/outbound/inmemory/InMemoryGrantableAuthorities` (+Test), `InMemorySecurityDatabase`-Map inkl. `Snapshot`/`restore` (+`InMemoryUnitOfWorkTest` Rollback) | - | - |
| WP5 | S2 | `PostgresSecurityStore`: Port implementieren, `SCHEMA_VERSION = 6`, Tabellen in `createInitialSchema`, Migration `fromVersion == 5` (nur Grantable-Tabellen), Validierungskonstanten/-sichten. Tests `PostgresSecurityIntegrationTest`: Versionskonstanten 5 -> 6, Tabellenzaehler (15 -> 17 usw.), Bereinigungsliste (Zeile ~593), alle `migratesVersionX...`-Simulationen droppen zusaetzlich die Grantable-Tabellen; neu: Migration 5 -> 6 mit Bestandsdaten, frisch = migriert, Version 7 abgelehnt, Persistenz nach Neustart, Atomaritaet, Paritaet zu InMemory | K4 | WP4 |
| WP6 | S2 | `SecurityAction` +3, Commands, `GrantableAuthoritiesView`, `SecurityUseCase` +3, Handler-Methoden (Guard zuerst, Eingabepruefung), `SecurityApplicationService` (Konstruktor, Delegation), `SecurityAssembly` (InMemory/Postgres), **Obergrenze in grant/revoke einhaengen** (Schritt 6 bzw. 4 aus E-1), `ServiceHarness`, `SecurityIntegrationTest` (Zeile ~355) anpassen; Tests: `SecurityRightsTest`, `SecuritySeederTest` (Admin enthaelt neue Rechte, idempotent), `UseCaseProtectionTest` (laeuft ohne Aenderung; bei Bedarf `dummy(...)`), `SecurityApplicationServiceAccessTest` (Rechte je Aktion), `SecurityIntegrationTest` (S2-AC1-AC22, Bestandsinstallation) | K1, K5, K6 | WP2, WP3, WP4 |
| WP7 | S2 (optional) | `SecurityCli` Befehl `grantable-authorities` + Hilfetext, `SecurityCliTest` | - | WP6 |
| WP8 | S3 | `AuditEvent` (+`details`, 5-Arg-Konstruktor), neuer domain-Helfer `AuditDetails`, `SystemLoggerAudit` (Log + JSON nur bei nicht leerem `details`); Tests `SystemAdaptersTest`, neue `AuditEventTest`/`AuditDetailsTest` (Kompatibilitaet, Escaping, `null`) | K7 | - |
| WP9 | S3 | `PostgresSecurityStore`: `details`-Spalte (Migration im selben Schritt 5 -> 6, Validierung, `insertAuditEvent`); PG-Tests: Bestandszeilen -> `''`, Schreiben/Lesen `details`, `migratesVersion...` droppen `details` | K4 | WP5, WP8 |
| WP10 | S3 | Handler: `SUCCESS`-Ereignis nach `save`/`delete` (Revoke: Subjekt/Autoritaet **vor** dem Loeschen lesen) und fuer Konfig-SET/CLEAR; Tests: ein Ereignis je Mutation, keines bei Idempotenz/Fehler/anonym, Reihenfolge Guard -> `SUCCESS`, InMemory = Postgres (AC1-AC11) | K1 | WP2, WP6, WP8 |
| WP11 | S4 | `SecuritySeeder` Zeile `setAllowedAuthorities(...)` -> Merge (E-8); `SecuritySeederTest` (AC1-AC5, AC7), `SecurityIntegrationTest` (Neustart, AC6), PG (AC8) | K1(nur Test), K4(nur Test) | - |
| WP12 | S5 | `PostgresSecurityStore.register` -> `NotFoundException`; PG-Paritaetstest (AC1-AC6), kein Eintrag in `sec_targets` | K4 | - |
| WP13 | S6 | `SecurityAccessPolicy.permittedTargets` (+Test), `AccessGuard.permittedTargets` (+Test), Handler `getUsersWithAuthority/getPermission/getPermissions` (E-10), Tests Matrix AC1-AC15 inkl. Paritaet PG | K1, K2, K3, K6 | WP1, WP2 (WP3 fuer Datei K3 sequenziell) |

Empfohlene Reihenfolge: WP1 -> WP2 und parallel WP3/WP4 -> WP5 -> WP6 (-> WP7) -> WP8 -> WP9 -> WP10 -> WP13; WP11 und WP12 jederzeit (K4-Konflikt mit WP5/WP9 beachten, ggf. nach WP9).

## 5. Testplan und Pruefkommandos

- **Unit (U):** Policy-Matrizen (Obergrenze, `permittedTargets`) mit echten Policy-Objekten und `TestFixtures`; Guard-Verhalten in `AccessGuardTest`; Handler-/Service-Tests ueber `ServiceHarness` (TARGET-Pfad: `when(guard.isPermitted(eq(action), eq(root))).thenReturn(false)`), je Test eigene Objekte (keine geteilten Felder). Neue Bestandstests-Anpassungen sind auf Konstruktorparameter (`ServiceHarness`), Versionskonstanten und Schema-Down-Simulationen beschraenkt; fachliche Bestandstests bleiben unveraendert.
- **Integration (I):** `SecurityIntegrationTest` ueber `SecurityAssembly.create(...)` mit `FastPasswordHasher`, Helfer `adminAssembly()`; Testfigur aus `README.md` (Maria, Walter, Admin, Anonym, C1/C2, Manager/Inspector).
- **PostgreSQL (PG):** nur lokal gegen `security/docker-compose.postgres-test.yml` (Port 55433); CI startet keine Dienste. Paritaet fuer S1 (AC1/2/5-8/11/15-17/21), S2 (AC1-18, 23-29), S3, S4, S5, S6.
- Kommandos in `security/` (Build-Umgebung zuerst laden, siehe `security/AGENTS.md`):
  - `mvn test 2>&1 | Select-String 'Tests run:|ERROR|BUILD'`
  - `mvn '-Dsecurity.postgres.tests=true' '-Dtest=PostgresSecurityIntegrationTest,PostgresCliProcessIntegrationTest' test 2>&1 | Select-String 'Tests run:|ERROR|BUILD'`
  - Gate vor Release: `mvn --batch-mode --no-transfer-progress clean verify '-Dsecurity.postgres.tests=true' '-Dsecurity.postgres.restore.rehearsal=true'`
- Zusaetzliche Pflichtfaelle: Rollback bei Fehler in `set...` (InMemory und PG); Restore einer Version-5-Datenbank -> Migration (S2-AC28); `UseCaseProtectionTest` gruen; Architekturpruefung per Import-Suche (`domain` ohne Importe aus `application/ports/adapters/bootstrap`).

## 6. Restrisiken

| Nr | Risiko | Behandlung |
|---|---|---|
| R-1 | **Fail-open** (A-4): Jede Rolle, die transitiv `PERMISSION_GRANT/REVOKE` enthaelt, ist ohne Konfiguration je Typ unbeschraenkt (auch Wrapper-Rollen, Zweitrollen, direktes Einzelrecht). Eine Manager-Obergrenze wirkt nur, wenn alle Halterrollen des Akteurs konfiguriert sind. | Betriebsregel und Doku: fuer jede delegierende Rolle und jeden Typ explizit konfigurieren (leere Menge = Sperre). Option fuer PO/Strategist (nicht umgesetzt): "fail-closed fuer `TARGET`" waere kompatibel, weil der Pfad neu ist, widerspricht aber S2-AC8/Anfrage "nicht konfiguriert = heutiges Verhalten". |
| R-2 | Obergrenze erfasst weder Gruppenmitgliedschaft noch Rollenaenderungen (S2-OUT). Delegation von `GROUP_MEMBER_ADD` auf Gruppen mit Rechten kann die Grenze umgehen. | Delegierende Rollen enthalten kein `GROUP_MEMBER_*`/`ROLE_*`; Folgestory "Obergrenze fuer Mitgliedschaften" empfohlen. |
| R-3 | Wurzelrecht-Inhaber und Manager auf der Wurzel sind von der Obergrenze ausgenommen (A-3); `Manager@Wurzel` hebelt sie aus. | Wurzel-Freigabe bleibt {Administrator}; Vergabe auf der Wurzel ist Administratorsache. |
| R-4 | Verweigerungen durch Obergrenze/Eskalation hinterlassen keine Spur: das `ALLOWED`-Ereignis liegt in der Transaktion und wird mit zurueckgerollt (wie 1.0.0 bei Eskalation). | Folgeempfehlung: unabhaengiges `DENIED`-Ereignis bei Obergrenzen-/Eskalationsverletzung (aendert "genau ein Ereignis", daher PO-Entscheid). |
| R-5 | Der Service-Lock gilt je JVM; bei mehreren Instanzen gegen dieselbe Datenbank (Read Committed) sind Konfigurationsaenderung und parallele Vergabe nicht serialisiert (bestehende Grenze, wie `assertAdministratorRemains`); Seeder-Merge nur beim ersten Start betroffen. | Dokumentieren; keine neue Verschlechterung. |
| R-6 | Existenz von Benutzer-/Autoritaets-IDs ist fuer `TARGET`-Akteure beim Vergeben ablesbar (`NotFoundException`, S1-AC18). Beim Lesen vermieden (leere Ergebnisse). | Akzeptiert (IDs sind fortlaufend, keine Namen); bei Bedarf per Sicherheitsentscheid nachschaerfen. |
| R-7 | Downgrade auf 1.0.0 mit Schema 6 nicht unterstuetzt (`unsupported version`). | Release-Hinweis, Backup vor Upgrade. |
| R-8 | Neue `DENIED`-Ziele und der leicht abweichende Ziel-Inhalt koennen Audit-Auswerter ueberraschen. | Release-Hinweis (E-2). |

## 7. Release-Hinweise (Pflichtinhalt) und Abschluss
Schema 5 -> 6 automatisch und nicht rueckwaerts; Seeder fuehrt Wurzel-Freigabe zusammen; Postgres wirft `NotFoundException` statt `IllegalArgumentException`; drei neue `SecurityUseCase`-Methoden und neue Systemrechte `SECURITY_GRANTABLE_AUTHORITIES_*`; `AuditEvent.details` und Ziel von `DENIED`-Ereignissen; Konfigurationsempfehlung R-1; `web-admin` unveraendert (separater Version-Pin-PR).

Nach Abschluss in `security/AGENTS.md` pruefen/ergaenzen: Muster "`authenticateFor` -> `isPermitted(Wurzel)` -> `require` bzw. `requireOnTarget`" fuer zielbezogene Aktionen; Regel "neue Schema-Version nur ein Migrationsschritt je Release"; Hinweis, dass Postgres-Migrationstests bei jeder Schema-Erhoehung die Down-Simulationen und Tabellenzaehler anpassen muessen.
