# AGENTS.md (Projekt `security`)

Java-17-Bibliothek fuer Benutzer-, Gruppen-, Rollen- und Rechteverwaltung mit interaktiver CLI. Maven-Koordinaten: `de.oopexpert.security:security`; die Version folgt dem Release im Root-`pom.xml`. Basis-Package: `de.oopexpert.security`.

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

- Erfolg des Testlaufs: `BUILD SUCCESS` ohne Failures/Errors; nicht mit `-q` laufen lassen (dann keine Ausgabe). Kompakt: `mvn test 2>&1 | Select-String 'Tests run:|ERROR|BUILD'`.
- PostgreSQL-18-Integrationstests und Restore-Rehearsal verwenden die getrennte lokale Compose-Instanz auf Port 55433. Die Integrationstests leeren ihr `public`-Schema; niemals eine produktive oder anderweitig genutzte Datenbank konfigurieren.
- Beim Ausfuehren von Maven aus PowerShell System-Properties wie `-Dsecurity.postgres.tests=true` als Argument quoten, damit sie unveraendert an Maven weitergegeben werden.
- Es gibt keinen Maven Wrapper und keinen Projekt-Linter. GitHub Actions liegen in `.github/workflows/` und validieren Pull Requests sowie Pushes auf `main`.
- Build-Umgebung vor dem ersten `mvn`-Aufruf jeder Session pruefen (`mvn` ist nicht zwingend im PATH, `JAVA_HOME` kann auf ein JRE zeigen):
  1. Existiert `$env:USERPROFILE\.agent-env\java-maven.ps1`, mit `. $env:USERPROFILE\.agent-env\java-maven.ps1` laden (im selben Befehl wie `mvn`).
  2. Danach `Get-Command mvn` und `Test-Path "$env:JAVA_HOME\bin\javac.exe"` pruefen; `JAVA_HOME` muss ein JDK 17+ sein, ein JRE reicht nicht.
  3. Fehlt etwas: Benutzer nach Maven-Home und JDK-Home fragen (nicht raten, Platte nicht durchsuchen), dann die Datei aus Schritt 1 mit `$env:JAVA_HOME=...` und `$env:Path=...` anlegen und Schritt 2 wiederholen. Keine Pfade in AGENTS.md oder Projektdateien eintragen.

## Git
- Git-Repo liegt in `security/` (Branch `main`, `origin` = `https://github.com/oopexpert/oopsecurity.git`); Git-Befehle nur dort ausfuehren.
- Vor jedem Commit `git config --local user.name` und `git config --local user.email` pruefen; falls Werte fehlen, Benutzer fragen und nur lokal setzen (`git config user.name`/`user.email` ohne `--global`).
- Keine Commits, Pushes oder Loeschungen ohne ausdrueckliche Anweisung.

## GitHub Actions und Releases
- `verify.yml` laeuft bei Pull Requests und Pushes auf `main`; es fuehrt `clean verify` mit PostgreSQL-18-Integrationstests und Restore-Rehearsal aus.
- `release-please.yml` wird manuell auf `main` gestartet. Erster Lauf erstellt/aktualisiert den Release-PR; den vorgeschlagenen POM-Bump, das Manifest und den Changelog pruefen. Fuer Release-Please-PRs, deren Checks nicht automatisch anlaufen, den Verify-Workflow manuell mit der Release-Branch als `ref` starten.
- Nach dem Merge den Release-Please-Workflow erneut manuell starten. Er erstellt Tag und Draft-Release und ruft die Release-Pipeline auf. Diese testet den getaggten Stand mit denselben Gates, laedt das JAR hoch und publiziert das Release nur bei Erfolg.
- Beim initialen Release koennen `release-as` und `bootstrap-sha` einmalig in `release-please-config.json` noetig sein; nach dem ersten gemergten Release-PR muessen diese Bootstrap-Werte entfernt werden. Manifest und Root-`pom.xml` vor dem ersten Lauf auf den bisherigen Versionsstand abstimmen.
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
- Der letzte Admin darf weder geloescht werden (`LastAdminDeleteException`) noch sein Admin-Recht verlieren (`LastAdminRightRevokeException`), auch nicht per `removeMember` oder `removeRightFromRole` (Mutation, Pruefung via `AdministrationPolicy.assertAdministratorRemains`, bei Fehler Rollback; die In-Memory-Repos teilen Objektinstanzen, also Mutation vor `save` manuell zuruecknehmen). Aenderungen an `AdministrationPolicy` muessen das erhalten.
- Passwoerter nur gehasht ueber `PasswordHasherPort` speichern, nie im Klartext und nicht loggen (auch nicht in Audit-Ereignissen). Mindestlaenge 8 Zeichen.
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
