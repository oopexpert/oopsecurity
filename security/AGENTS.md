# AGENTS.md (Projekt `security`)

Java-17-Bibliothek fuer Benutzer-, Gruppen-, Rollen- und Rechteverwaltung mit interaktiver CLI. Maven-Koordinaten: `de.oopexpert.security:security`; die Komponentenversion wird in `pom.xml` gepflegt und ueber Release Please verwaltet. Basis-Package: `de.oopexpert.security`.

## Harte Randbedingungen
- Keine Runtime-Dependencies (nur JDK-Klassen). Test-Dependencies nur mit `<scope>test</scope>`: JUnit 5 (`junit-jupiter`) und Mockito (`mockito-junit-jupiter`).
- Tests laufen ueber `mvn test` (Surefire, JUnit 5).
- Keine Plugin-Executions in der `pom.xml`, die Eclipse/m2e nicht kennt (z. B. `exec-maven-plugin` zum Testlauf), da sie Lifecycle-Mapping-Fehler erzeugen.
- Java-Level bleibt 17 (`<release>17</release>`, keine Preview-Features). Quellcode ist UTF-8; die PowerShell-Konsole zeigt Umlaute verfaelscht an, Encoding per Byte-Pruefung (`[IO.File]::ReadAllBytes`) beurteilen.

## Build und Test
Alle Befehle im Verzeichnis `security/` ausfuehren (PowerShell).

| Zweck | Befehl |
|---|---|
| Kompilieren | `mvn compile` |
| Jar bauen | `mvn package` |
| Tests kompilieren | `mvn test-compile` |
| Tests ausfuehren | `mvn test` |
| PostgreSQL-18-Integrationstests | `mvn '-Dsecurity.postgres.tests=true' '-Dtest=PostgresSecurityIntegrationTest,PostgresCliProcessIntegrationTest' test` |
| Vollstaendiger PostgreSQL-18- und Restore-Gate | `mvn --batch-mode --no-transfer-progress clean verify '-Dsecurity.postgres.tests=true' '-Dsecurity.postgres.restore.rehearsal=true'` |
| Interaktive CLI | `java -cp target\classes de.oopexpert.security.bootstrap.SecurityBootstrap` |
| Demo | `java -cp target\classes de.oopexpert.security.bootstrap.SecurityBootstrap demo` |

- Das Initialpasswort des Seed-Admins ist zufaellig und wird beim CLI-Start ausgegeben; mit `$env:SECURITY_ADMIN_PASSWORD` laesst es sich vorgeben. Es gilt nur beim ersten Anlegen und muss beim ersten Login per `passwd` geaendert werden.

- Erfolg von Maven-Laeufen: `BUILD SUCCESS` ohne Failures/Errors; nicht mit `-q` laufen lassen. Bei Test-/Buildbefehlen die Ausgabe kompakt filtern, z. B. `mvn test 2>&1 | Select-String 'Tests run:|ERROR|BUILD'` oder fuer den Web-Admin `mvn package 2>&1 | Select-String 'Tests run:|ERROR|BUILD'`.
- PostgreSQL-18-Integrationstests und Restore-Rehearsal verwenden die getrennte lokale Compose-Instanz auf Port 55433. Die Integrationstests leeren ihr `public`-Schema; niemals eine produktive oder anderweitig genutzte Datenbank konfigurieren.
- Beim Ausfuehren von Maven aus PowerShell System-Properties wie `-Dsecurity.postgres.tests=true` als Argument quoten, damit sie unveraendert an Maven weitergegeben werden.
- Es gibt keinen Maven Wrapper und keinen Projekt-Linter. GitHub Actions liegen in `.github/workflows/` und validieren Pull Requests sowie Pushes auf `main`.
- Build-Umgebung vor dem ersten `mvn`-Aufruf jeder Session pruefen (`mvn` ist nicht zwingend im PATH, `JAVA_HOME` kann auf ein JRE zeigen):
  1. Existiert `$env:USERPROFILE\.agent-env\java-maven.ps1`, mit `. $env:USERPROFILE\.agent-env\java-maven.ps1` laden (im selben Befehl wie `mvn`).
  2. Danach `Get-Command mvn` und `Test-Path "$env:JAVA_HOME\bin\javac.exe"` pruefen; `JAVA_HOME` muss ein JDK 17+ sein, ein JRE reicht nicht.
  3. Fehlt etwas: Benutzer nach Maven-Home und JDK-Home fragen (nicht raten, Platte nicht durchsuchen), dann die Datei aus Schritt 1 mit `$env:JAVA_HOME=...` und `$env:Path=...` anlegen und Schritt 2 wiederholen. Keine Pfade in AGENTS.md oder Projektdateien eintragen.

## Git
- Das Git-Repo liegt im Monorepo-Root (`origin` = `https://github.com/oopexpert/oopsecurity.git`); Git-Befehle im Root ausfuehren.
- Vor jedem Commit `git config --local user.name` und `git config --local user.email` pruefen; falls Werte fehlen, Benutzer fragen und nur lokal setzen (`git config user.name`/`user.email` ohne `--global`).
- Keine Commits, Pushes oder Loeschungen ohne ausdrueckliche Anweisung.

## GitHub Actions und Releases
- `.github/workflows/security-verify.yml` prueft bei relevanten Pull Requests und Pushes auf `main` die Standard-Maven-Tests. CI darf keine PostgreSQL-Dienste starten. PostgreSQL-18-Integrationstests und Restore-Rehearsal nur lokal gegen die getrennte Testinstanz ausfuehren.
- `release-please.yml` wird manuell auf `main` gestartet. Erster Lauf erstellt/aktualisiert die Komponenten-Release-PRs; POM-Bumps, Manifest und Changelogs pruefen. Fuer Release-Please-PRs, deren Checks nicht automatisch anlaufen, den Komponenten-Verify-Workflow manuell mit der Release-Branch als `ref` starten.
- Nach dem Merge den Release-Please-Workflow erneut manuell starten. Er erstellt Komponenten-Tags und Draft-Releases und ruft die passenden Release-Jobs direkt auf. Der Security-Job fuehrt Standardtests aus und publiziert JAR und Maven-Artefakt nur bei Erfolg.
- Beim initialen Komponenten-Release kann `release-as` in der Root-`release-please-config.json` noetig sein; Manifest und Komponenten-POM vor dem ersten Lauf auf denselben Versionsstand abstimmen. Die temporaere `bootstrap-sha`-Regel steht im Root-`AGENTS.md`.
- Release-Please benoetigt `contents`, `issues` und `pull-requests`-Schreibrechte sowie die Repository-Einstellung, die Actions das Erstellen von Pull Requests erlaubt. Ein wegen erforderlicher Freigabe blockierter PR-Workflow muss in GitHub Actions freigegeben werden.
- `.opencode/` ist lokale Agent-Konfiguration und ignoriert; beim gezielten Staging nie hinzufuegen.

## Architektur (Ports and Adapters)
Abhaengigkeiten zeigen nur nach innen: `adapters`/`bootstrap` -> `application` -> `ports` -> `domain`.
- `domain.model` - Entitaeten (`User`, `Group`, `Role`, `Right`, `Permission`, `SecuredObject`, `LoginSession`, `SecuritySystem`), `SecurityAction`, `SecurityRights`, `SecurityDefaults`, `AuditEvent`, typisierte IDs in `ids`, Exceptions in `exception` (Basis: `SecurityDomainException`).
- `domain.service` - Fachlogik (`AuthorizationPolicy`, `AdministrationPolicy`, `SecurityAccessPolicy`, Hierarchie-Resolver, `UserValidation`).
- `ports.inbound` - `SecurityUseCase`, `command.*Command`-Records und `view.*View`-Records (unveraenderliche Rueckgabetypen, kein Passwort-Hash).
- `ports.outbound` - `*Port`-Interfaces (Repositories, `SessionPort`, `PasswordHasherPort`, `IdGeneratorPort`, `SecuredObjectResolverPort`, `AuditPort`, `ClockPort`).
- `application` - `SecurityApplicationService` (Use Case, Lese-/Schreibsperre), `AccessGuard` (Authentifizierung, Rechtepruefung, Audit), `SecuritySeeder` (System-Rechte/-Rollen/Seed-Admin), `ViewMapper`.
- `adapters.outbound.inmemory` - In-Memory-Implementierungen, `Pbkdf2PasswordHasher`.
- `adapters.outbound.postgres` - PostgreSQL-JDBC-Persistenz, Schema-Migrationen und transaktionale Audit-Persistenz.
- `adapters.outbound.system` - `SystemClock`, `SystemLoggerAudit`.
- `adapters.inbound.cli.SecurityCli` - interaktive CLI.
- `bootstrap` - `SecurityAssembly` (Verdrahtung via `create()`/`create(SecurityConfig)`), `SecurityConfig`, `SecurityBootstrap` (Einstieg), `SecurityDemo`.

Regeln:
- `domain` importiert nichts aus `adapters`, `application`, `ports` oder `bootstrap` (aktuell eingehalten; beibehalten).
- `ports` und `application` importieren nichts aus `adapters` oder `bootstrap`.
- Neue Funktionalitaet: Command in `ports.inbound.command`, Methode in `SecurityUseCase`, Umsetzung in `SecurityApplicationService`, Fachregeln in `domain`. Jede neue Use-Case-Methode braucht eine `SecurityAction` (Recht `SECURITY_<AKTION>`, Zuordnung zu den Rollen in `SecurityRights`) und als erste Anweisung den Guard-Aufruf; `UseCaseProtectionTest` schlaegt sonst fehl. Rueckgabe nur als Views. Neue Persistenz/Infrastruktur nur hinter einem `*Port`.
- Neue Implementierungen werden ausschliesslich in `bootstrap.SecurityAssembly` verdrahtet.
- Fachliche Fehler sind Subklassen von `SecurityDomainException`; keine generischen `RuntimeException`s fuer Domainfehler.

## Fachliche Invarianten
- Selbstabsicherung (Dogfooding): Die Verwaltung schuetzt sich mit dem eigenen Rechtemodell. Offen sind nur `login`, `logout`, `currentLogin`; `changeOwnPassword` verlangt Login und altes Passwort. Alles andere laeuft ueber `AccessGuard.require(action, target)` bzw. gefilterte Lesezugriffe; ohne Login `NotAuthenticatedException`, ohne Recht `AccessDeniedException`, bei offenem Passwortwechsel `PasswordChangeRequiredException`.
- System-Rollen `Security Administrator` (enthaelt `Security GroupMaintainer`, `SECURITY_ADMIN` und alle uebrigen Aktionsrechte) und `Security GroupMaintainer` werden von `SecuritySeeder` bei jedem Start abgeglichen. Systemobjekte (beide Rollen, Seed-Admin `security_admin`) sind unveraenderlich bzw. nicht loeschbar (`SystemObjectProtectedException`).
- Keine Rechteausweitung: Nicht-Administratoren duerfen nur Rechte vergeben/entziehen und Rollen-/Gruppeninhalte aendern, die sie auf dem Ziel selbst besitzen (`PrivilegeEscalationException`, Logik in `SecurityAccessPolicy`).
- Zielbezogene Aktionen (`grantPermission`, `revokePermission`, Lesen von Berechtigungen) folgen dem Muster `guard.authenticateFor` als erste Anweisung, dann Wurzelrecht (`isPermitted` auf der Wurzel, danach `require`, Verhalten wie 1.0.0) oder sonst `guard.requireOnTarget` (Recht exakt auf dem Ziel, keine Vererbung). Im Ziel-Scope ist jeder Zugriffsmangel dieselbe `AccessDeniedException` (kein Existenz-Orakel). Eskalationspruefung und Obergrenze (`GrantableAuthoritiesPort`, je Halterrolle und Objekttyp; Administratoren und Wurzelrecht-Inhaber ausgenommen) gelten auch fuer den Zweig "Permission existiert schon".
- PostgreSQL-Schema: je Release nur ein Migrationsschritt (`SCHEMA_VERSION`); bei jeder Erhoehung die Down-Simulationen und Tabellenzaehler in `PostgresSecurityIntegrationTest` anpassen und die versionsabhaengigen Validierungssichten ergaenzen. Ein Rueckweg auf aeltere Bibliotheksversionen wird nicht unterstuetzt.
- `AuditEvent` ist oeffentlich: neue Komponenten nur zusaetzlich zum bestehenden Konstruktor, Details ueber `AuditDetails` (maskiert), keine Passwoerter oder Hashes.
- Der letzte Admin darf weder geloescht werden (`LastAdminDeleteException`) noch sein Admin-Recht verlieren (`LastAdminRightRevokeException`), auch nicht per `removeMember` oder `removeRightFromRole` (Mutation, Pruefung via `AdministrationPolicy.assertAdministratorRemains`, bei Fehler Rollback; die In-Memory-Repos teilen Objektinstanzen, also Mutation vor `save` manuell zuruecknehmen). Aenderungen an `AdministrationPolicy` muessen das erhalten.
- Passwoerter nur gehasht ueber `PasswordHasherPort` speichern, nie im Klartext und nicht loggen (auch nicht in Audit-Ereignissen). Mindestlaenge 8 Zeichen.
- Der Seed-Admin muss sein Initialpasswort beim ersten Login aendern (`PasswordChangeRequiredException`). Consumer duerfen diese Pflicht nicht umgehen: `changeOwnPassword` und `updateUser` auf das eigene Konto heben sie auf, auch beim Zuruecksetzen auf das alte Passwort. Tests, die den Erstwechsel absichern, nie abschwaechen, nur um einen Consumer gruen zu bekommen.
- Mutationen laufen unter dem Schreib-Lock des Service, aber Passwort-Pruefungen beim Login bewusst ausserhalb des Locks.

## Code-Stil
- 4 Leerzeichen Einrueckung, oeffnende Klammer in derselben Zeile.
- Explizite Einzel-Imports, keine Wildcards; Projekt-Imports vor `java.*`.
- Utility-/Bootstrap-Klassen sind `final` mit privatem Konstruktor.
- Typisierte IDs und Command-Records statt rohen Strings/Parametern.
- Bezeichner Englisch ohne Umlaute; Benutzertexte (CLI-Ausgaben, Fehlermeldungen) Deutsch.
- Bestehenden Stil der Nachbardateien uebernehmen; keine unbeteiligten Refactorings oder Formatierungsaenderungen.

## Tests schreiben
- Struktur spiegelt `src/main` (z. B. `domain/service/AuthorizationPolicyTest`). Eine Testklasse pro Produktionsklasse bzw. Themenbereich.
- Unit-Tests sind isoliert: Abhaengigkeiten (Ports, Policies, Resolver) per `Mockito.mock(...)` lokal im Testfall; keine `static`/Instanz-Felder mit veraenderlichem Zustand, kein gemeinsames `@BeforeEach`-Setup. Jeder Test baut sich seine Objekte selbst (siehe `application/ServiceHarness`, `testsupport/TestFixtures`).
- `ServiceHarness` stellt einen gemockten `AccessGuard` bereit, der alles erlaubt und `principal` (User 99) als Akteur liefert. Zugriffsregeln werden in `SecurityApplicationServiceAccessTest`, `AccessGuardTest` und `SecurityAccessPolicyTest` getestet.
- Fachfehler per `assertThrows(<Exception>.class, ...)` pruefen.
- Mockito `thenAnswer`: `invocation.getArgument(n)` zuerst in eine typisierte lokale Variable lesen, erst dann an `Set.of(...)` geben (sonst `ClassCastException` durch Varargs-Inferenz).
- Adapter-Tests liegen im selben Package wie der Adapter (`InMemorySecurityDatabase` ist package-private) und nutzen je Test eine eigene Datenbank.
- Prozess-Integrationstests muessen plattformuebergreifend den passenden Java-Launcher verwenden (`java.exe` unter Windows, `java` unter Linux/macOS); CI laeuft auf Linux, lokale Entwicklung kann Windows sein.
- `SecurityIntegrationTest` ist der End-to-End-Test ueber `SecurityAssembly.create(...)`; jeder Test erzeugt eine eigene Assembly. Mit `testsupport/FastPasswordHasher` (ueber `SecurityConfig.withPasswordHasher`) und konfiguriertem Initialpasswort bleibt er schnell; der Seed-Admin muss sich zuerst anmelden und sein Passwort aendern (Helfer `adminAssembly()`).
- `UseCaseProtectionTest` prueft per Reflection, dass jede Use-Case-Methode ausser `login`/`logout`/`currentLogin` anonyme Aufrufer ablehnt. Er baut Commands mit `null`-Komponenten: Command-Records ohne Konstruktorpruefung, Guard vor dem Zugriff auf Command-Inhalte, neue Parametertypen in `dummy(...)` ergaenzen.
- Jede Aenderung an Domain- oder Application-Logik braucht mindestens einen Testfall; danach `mvn test`.

## Nicht anfassen
- `target/` (Build-Ausgabe), `.classpath`, `.project`, `.settings/` (Eclipse), sofern nicht ausdruecklich verlangt.

## React-Showcase (`showcase/`)
- React-, TypeScript-, CSS-, HTML-Quellen sowie npm-Manifeste und `package-lock.json` liegen ausschliesslich in `showcase/`. Maven-POM, Java-Quellen, JAR-Laufzeitabhaengigkeiten, Eclipse-Dateien und CI bleiben davon getrennt und werden durch diese Regeln nicht gelockert.
- Node.js `>=22.12` und npm sind die Frontend-Toolchain; npm ist der einzige Paketmanager. Frontend-Befehle im Verzeichnis `showcase/` ausfuehren. `showcase/package-lock.json` versionieren und Installationen mit `npm ci` reproduzieren.
- Frontend-Pruefungen: `npm run typecheck`, `npm test -- --run` und `npm run build`. Maven-Befehle bleiben separat; Showcase-Pruefungen laufen ueber `.github/workflows/showcase-verify.yml`.
- Das Showcase ist eine rein lokale, statische Demonstration mit ausschliesslich fiktiven Fixtures und fluechtigem UI-Zustand. Nur React-State, Reset und ein Reload stellen den Ausgangszustand her. Keine HTTP/API-/WebSocket-Zugriffe, Authentifizierung, produktive Verwaltung, echten Credentials/PII/Tokens, Telemetrie oder Browser-Persistenz (Storage, Cookies, IndexedDB).
- Simulierte Ergebnisse niemals als echte Java-Entscheidung darstellen. Jede Ansicht und jeder Zustand behalten einen sichtbaren Demo-Hinweis. Oberflaechen bleiben responsiv, semantisch und tastaturbedienbar; Fixture-Inhalte werden als React-Text gerendert.
- `showcase/node_modules/` und `showcase/dist/` sind Buildausgaben: nicht manuell bearbeiten und ignorieren. npm-Pakete gelten nur fuer das Frontend und aendern nicht die Vorgabe „keine Java-Runtime-Dependencies“.

## Lokale Web-Verwaltungsdemo (`web-admin/`)
- Die eigenstaendige lokale Consumer-Anwendung liegt in `web-admin/` und bleibt vom statischen `showcase/` getrennt. Keine `web-admin`-Runtime-Abhaengigkeit in das Bibliotheks-JAR aufnehmen; Server-Consumer baut gegen die gepinnte Bibliotheksversion aus GitHub Packages. Fuer lokale Offline-Arbeit kann die Bibliothek vorher mit `mvn install` installiert werden.
- Server-Build und Tests im Verzeichnis `web-admin/server/`, Frontend-Befehle in `web-admin/frontend/`. Siehe `web-admin/README.md` fuer `mvn test/package`, `npm ci`, `npm run typecheck`, `npm test -- --run` und `npm run build` in der korrekten Reihenfolge.
- Die Anwendung ist lokal und fluechtig: InMemory, Loopback-only, nur fiktive Daten, keine produktiven Zugangsdaten. Das zufaellige Initialpasswort wird ausschliesslich einmalig ueber eine verfuegbare lokale Console ausgegeben; niemals ueber HTTP oder Logs.
- HTTP-Handler verwenden nur `SecurityUseCase`, Commands und Views fuer Fachentscheidungen. Authentifizierte Requests binden synchron den Tokenkontext und bereinigen `ThreadLocal`/Tokenkontext in `finally`; `logoutSessionToken()` ist kein Request-Cleanup, da es widerruft.
- Auth-Cookies bleiben HttpOnly; Mutationen brauchen Same-Origin/CSRF-Pruefung. Der Reset ist eine bestaetigte, lokal und durch die Bibliothek autorisierte Runtime-Erneuerung; er invalidiert alle alten Tokens/Sitzungen und muss nebenlaeufigkeitssicher bleiben.
- Buildausgaben `web-admin/frontend/node_modules/`, `web-admin/frontend/dist/`, `web-admin/frontend/*.tsbuildinfo` und `web-admin/server/target/` nicht manuell bearbeiten. Der Web-Admin hat einen eigenen Root-CI-Workflow.
- Vor `mvn install` (Bibliothek) oder `mvn package` (Server) pruefen, ob eine Demo laeuft (Listener auf 8081/5175, `java.exe` mit `webadmin` in der Kommandozeile), und den Nutzer bitten, sie zu beenden. Vor `npm ci` im Web-Admin-Frontend ausserdem pruefen, ob ein `node.exe` mit `web-admin\frontend\node_modules\vite\bin\vite.js` laeuft; ein aktiver Vite-Prozess kann `esbuild.exe` sperren und `npm ci` mit `EPERM` verhindern. Unter Windows ueberschreibt Maven die vom Server geoeffnete Jar bzw. die Klassen im laufenden Betrieb; danach scheitern spaeter geladene Klassen mit HTTP 500 und allgemeiner UI-Meldung. Ein laufender Server ist nach jedem Neubau als veraltet zu betrachten und muss neu gestartet werden.
- Bei Fehlermeldungen aus einer laufenden Demo zuerst den Laufzeitstand klaeren (Prozessstart gegen Zeitstempel von Jar und `target/classes`, Antwort auf neue Routen), bevor Code oder Eingaben verdaechtigt werden. Einen Fehler gegen eine frische Instanz des aktuellen Builds mit synthetischem Passwort reproduzieren; echte Zugangsdaten nie nutzen oder erfragen.

## Abschluss groesserer Aufgaben
- Bei groesseren Features, Refactorings oder orchestrierten Vorhaben am Abschluss die einschlaegigen `AGENTS.md`-Regeln gegen die gewonnenen Projekterkenntnisse pruefen.
- Dauerhaft relevante neue Regeln oder Korrekturen in der passendsten `AGENTS.md` festhalten; bestehende Regeln nicht nur zur Beschreibung eines einmaligen Implementierungsdetails erweitern.
- Wenn keine Regelanpassung noetig ist, dies im Abschlussbericht kurz festhalten. Fuer triviale Einzelaufgaben ist kein gesonderter Reflexionsschritt erforderlich.
