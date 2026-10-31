# security

`security` ist eine einbettbare Java-17-Bibliothek fuer selbstgehostete Benutzer-, Gruppen-, Rollen- und objektbezogene Rechteverwaltung. Die interaktive CLI dient als Verwaltungs- und Diagnosewerkzeug. Das Projekt ist kein Identity Provider, kein SSO-Dienst und keine gehostete Plattform.

## Release-Hinweise

Releases verwenden Conventional Commits (`fix`, `feat`, `feat!`/`BREAKING CHANGE`). `fix` erzeugt Patch-, `feat` Minor- und Breaking-Change-Commits Major-Releases; `docs`, `test`, `ci`, `chore` und `refactor` erzeugen standardmaessig keinen Release.

Der initiale 1.0.0-Release wird in zwei manuellen Release-Please-Laeufen vorbereitet:

1. Workflow **Release Please** auf `main` starten. Der erste Lauf erstellt den Release-PR fuer `1.0.0`.
2. Workflow **Verify** manuell mit der Release-Branch als `ref` starten und die Standard-, PostgreSQL-18- und Restore-Tests pruefen.
3. Release-PR pruefen und mergen.
4. Workflow **Release Please** erneut auf `main` starten. release-please erkennt den gemergten Release-PR, erstellt Draft-Release und Tag. Der wiederverwendbare Tag-Workflow testet den Tag erneut, haengt das JAR an und publiziert das Release nur bei Erfolg.
5. Nach erfolgreicher 1.0.0-Veroeffentlichung die einmaligen Werte `release-as` und `bootstrap-sha` aus `release-please-config.json` entfernen und committen. Folgeversionen werden danach aus Conventional Commits berechnet.

Die Distribution erfolgt als JAR im GitHub Release, nicht ueber Maven Central.

### Unreleased

- PostgreSQL-Schema-Version 4 prueft beim Start erwartete Typen, Laengen und Constraints. Versionen 1 bis 3 werden transaktional migriert; unversionierte oder unbekannte `sec_*`-Schemata werden ohne automatische Reparatur abgelehnt.
- Admins koennen mit `revoke-user-sessions <userId>` alle CLI-Sitzungstoken eines Benutzers widerrufen.

## Funktionen

Artefakt: `de.oopexpert.security:security` mit der Version des jeweiligen GitHub Release-Tags; JAR-Download am Release.

- **Benutzer**: anlegen, aendern, loeschen, abfragen
- **Gruppen**: anlegen, umbenennen, soft-deaktivieren und Mitglieder (Benutzer oder andere Gruppen) hinzufuegen/entfernen
- **Rechte und Rollen**: Rechte definieren, Rollen aus Rechten und anderen Rollen zusammensetzen
- **Berechtigungen**: Rollen oder Rechte an Benutzer oder Gruppen auf einem geschuetzten Objekt vergeben und entziehen
- **Pruefung**: direkte und effektive Berechtigungen (inkl. Vererbung ueber Gruppen- und Rollenhierarchien)
- **Anmeldung**: Login, Logout, aktuelle Sitzung und Passwortwechsel (`changeOwnPassword`)
- **CLI-Sitzungen**: Administratoren koennen mit `revoke-user-sessions <userId>` alle CLI-Sitzungstoken eines Benutzers widerrufen.
- **Anmeldeschutz**: Nach fuenf fehlgeschlagenen Versuchen innerhalb von 15 Minuten wird ein Konto fuer 15 Minuten gesperrt; Werte sind ueber `SecurityConfig` anpassbar.
- **Administrator-Schutz**: Der letzte Administrator kann weder geloescht werden noch sein Admin-Recht verlieren (auch nicht durch Gruppen- oder Rollenaenderungen)
- **Selbstabsicherung**: Jede Verwaltungsoperation prueft Anmeldung und Recht; Entscheidungen und Logins werden protokolliert (`System.Logger` `de.oopexpert.security.audit`)
- **Audit**: Fachliche Ergebnisereignisse und ihre Sicherheitsdaten werden gemeinsam mit der Fachaenderung in einer Transaktion gespeichert; Denials und Login-Fehler werden separat persistiert.

## Voraussetzungen

- JDK 17 oder neuer
- Maven 3.x (optional, alternativ Build ueber Eclipse/m2e)

## Schnellstart

Alle Befehle im Projektverzeichnis ausfuehren (PowerShell):

```powershell
mvn package

# Interaktive CLI
java -cp target\classes de.oopexpert.security.bootstrap.SecurityBootstrap

# Demo
java -cp target\classes de.oopexpert.security.bootstrap.SecurityBootstrap demo
```

Beim ersten Start wird der Administrator `security_admin` angelegt. Sein Initialpasswort wird zufaellig erzeugt und beim Start der CLI einmalig ausgegeben (`SecurityAssembly.initialAdminPassword()`). Alternativ legt die Umgebungsvariable `SECURITY_ADMIN_PASSWORD` (bzw. `SecurityConfig.withInitialAdminPassword`) es fest. Es gibt kein festes Standardpasswort. Beim ersten Login muss das Passwort per `passwd` geaendert werden; Login- und Passwort-Kommandos fragen Passwoerter interaktiv und verdeckt ab. Bis zum ersten Passwortwechsel ist jede andere Aktion gesperrt.

### CLI-Befehle

Jeder Befehlsname kann als einmaliger Betriebssystem-Aufruf verwendet werden. `--json` aktiviert JSONL-Ausgabe: stdout enthaelt pro Ergebnis genau ein JSON-Objekt (`ok`, `command`, `data` bzw. `error`); stderr enthaelt ausschliesslich JSON-Ereignisse, z. B. Audit-Eintraege und ein neu erzeugtes Initialpasswort. Es erscheinen keine Text-Prompts; Passwort-Eingaben erfolgen zeilenweise ueber stdin und nie als Passwortargument. Im interaktiven JSON-Modus (kein Befehlsname) wird ein JSON-Umschlag pro stdin-Zeile ausgegeben. Fehler haben Exit-Code 1, Erfolg Exit-Code 0.

```cmd
set SECURITY_POSTGRES_DRIVER=C:\tools\postgresql.jar
set SECURITY_POSTGRES_USER=security
set SECURITY_POSTGRES_PASSWORD=your-local-password
security.cmd --json config set-context local jdbc:postgresql://localhost:55433/security_it
security.cmd --json config current-context
security.cmd --json users
```

kubectl-aehnliche Kontexte liegen standardmaessig in `%USERPROFILE%\.security\config.properties` (POSIX: `~/.security/config.properties`); `SECURITY_CONFIG` kann den Pfad ueberschreiben. `config get-contexts`, `config use-context <name>` und `config view` verwalten bzw. zeigen Kontexte. Die Ausgabe von `config view` enthaelt keine Tokens.

`--session` schaltet Tokenverwendung fuer einen Einzelaufruf ein. `login <username> --session` fragt das Passwort verdeckt, legt ein 8 Stunden gueltiges serverseitiges PostgreSQL-Token an und speichert das Bearer-Token fuer den aktuellen Context lokal. Folgebefehle koennen mit `session <befehl> ...` oder `--session <befehl> ...` laufen; jeder Aufruf validiert das Token in PostgreSQL. `session logout` widerruft es. Nach einem Passwortwechsel wird das Token rotiert, damit die Automationssitzung fortgesetzt werden kann. Tokenablauf wird beim Befehl geprueft; es gibt keine automatische Verlaengerung.

```cmd
security.cmd --json login security_admin --session
security.cmd --json session users
security.cmd --json session logout
```

Fuer JDBC-Credentials `SECURITY_POSTGRES_USER` und `SECURITY_POSTGRES_PASSWORD` setzen. `SECURITY_CONFIG` kann auf eine getrennte Config zeigen, z. B. fuer CI. `security.cmd` nutzt `SECURITY_POSTGRES_DRIVER` oder `lib\postgresql.jar`; der Treiber bleibt ausserhalb des Bibliotheks-JARs.

```
users | groups | rights | roles
create-user <name>
update-user <userId> <name> [--password]
delete-user <userId>
create-group <name>
rename-group <groupId> <newName>
delete-group <groupId>
add-member <groupId> <user|group> <memberId>
remove-member <groupId> <user|group> <memberId>
create-right <name>
rename-right <rightId> <newName>
delete-right <rightId>
create-role <name>
rename-role <roleId> <newName>
delete-role <roleId>
add-right <roleId> <right|role> <authorityId>
remove-right <roleId> <right|role> <authorityId>
register-object <id> <typeId>
unregister-object <id> <typeId>
grant <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
revoke <permissionId>
permissions <user|group> <subjectId>
effective <user|group> <subjectId>
check <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
login <username>
passwd
logout | whoami
revoke-user-sessions <userId>
help | quit
```

Ohne Anmeldung sind nur `login`, `logout` und `whoami` nutzbar.

## Verwendung als Bibliothek

Die Bibliothek ist fuer Java 17 ausgelegt und hat keine Runtime-Dependencies. Der folgende Ablauf ist als Consumer-artiger Integrationstest unter `src/test/java/de/oopexpert/security/consumer/LibraryConsumerQuickstartTest.java` ausgefuehrt und kann mit `mvn -Dtest=LibraryConsumerQuickstartTest test` geprueft werden. Er verwendet die oeffentliche Assembly-, Use-Case-, Command- und View-API sowie `SecurityDefaults` aus `domain.model` als Konstante fuer den Seed-Administrator:

```java
SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
        .withInitialAdminPassword("initial-admin-password"));
SecurityUseCase useCase = assembly.useCase();

LoginSessionView login = useCase.login(new LoginCommand(
        SecurityDefaults.ADMIN_USERNAME, "initial-admin-password"));
useCase.changeOwnPassword(new ChangeOwnPasswordCommand(
        "initial-admin-password", "ein-neues-passwort"));

UserView alice = useCase.createUser(new CreateUserCommand("alice", "alice-secret"));
RightView read = useCase.createRight(new CreateRightCommand("DOCUMENT_READ"));
useCase.grantPermission(new GrantPermissionCommand(alice.subjectId(), read.authorityId(), assembly.rootTarget()));

boolean permitted = useCase.hasPermission(
        alice.subjectId(), read.authorityId(), assembly.rootTarget());
// permitted == true
```

Der Use Case liefert unveraenderliche Views (`UserView`, `GroupView`, `RoleView`, `RightView`, `PermissionView`, `LoginSessionView`, `SecuredObjectView`). Passwoerter werden nur als Eingaben angenommen; Passwort-Hashes und veraenderliche Domain-Objekte werden nicht zurueckgegeben. `getPermittedSecuredObjects` liefert stabile `SecuredObjectView`-IDs; die Consumer-Anwendung laedt die zugehoerigen Business-Objekte aus ihrem eigenen Repository. Die oeffentlichen Signaturen verwenden ausserdem typisierte IDs und `SecuredObject` als Zieltyp; diese benoetigten Typen liegen im Package `domain.model` und gehoeren damit ebenfalls zur Consumer-API. Die Sitzung gilt je Thread (`ThreadLocal`), weshalb die Bibliothek damit keinen verteilten Web-Session-Dienst bereitstellt.

Gruppen koennen selbst Permission-Ziele sein. Eine GroupMaintainer-Permission wird auf der konkreten Gruppe vergeben, z. B. als `new SecuredObjectId(team.id().value(), Group.class.getName())`; dadurch gilt sie nur fuer diese Gruppe. Der Group-Maintainer benoetigt passende `GROUP_MEMBER_ADD`, `GROUP_MEMBER_REMOVE` bzw. `GROUP_READ`-Rechte fuer die jeweilige Gruppe.

Fuer eigene Business-Objekte implementiert die nutzende Anwendung `BusinessObjectResolverPort` und liefert dort die kanonische Live-Instanz fuer eine stabile `SecuredObjectId`. Ein Objekt muss dem Security-System pro Prozessstart als Berechtigungsziel registriert werden; der Resolver allein schaltet es nicht frei. Der Resolver ist zustandslos bzw. unabhaengig vom Security-Register und kann dieselbe Business-ID nach einem Assembly-Neustart erneut aufloesen:

```java
BusinessObjectResolverPort businessObjects = id -> businessRepository.findById(id)
        .map(BusinessSecuredObject.class::cast);

SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
        .withBusinessObjectResolver(businessObjects));
```

Der Resolver ist fuer die Existenz und das Laden der Business-Entitaet zustaendig. `registerSecuredObject`/`unregisterSecuredObject` markieren nur, ob deren ID als Sicherheitsziel freigegeben ist; das Sicherheitsmodul speichert oder loescht die Business-Entitaet nicht. Der Resolver muss seine `typeId`/ID-Abbildung ueber Neustarts stabil halten und beim Registrieren eine passende kanonische Instanz liefern. Fehlende Business-Objekte muessen als `Optional.empty()` aufgeloest werden. `SecuritySystem` und Gruppen werden intern vom Security-System aufgeloest.

Der Consumer stellt bei PostgreSQL den JDBC-Treiber und eine `DataSource` selbst bereit. PostgreSQL initialisiert eine leere Datenbank mit Schema-Version 4; vorhandene unversionierte oder nicht unterstuetzte `sec_*`-Schemata werden fail-closed abgelehnt (Details siehe [Persistenz- und Transaktionsvertraege](#persistenz--und-transaktionsvertraege)).

Ein CLI-orientiertes Beispiel steht in `SecurityDemo`; der Consumer-Quickstart oben ist unabhaengig von der CLI und wird in jedem normalen Maven-Testlauf ausgefuehrt.

## Selbstabsicherung

Die Verwaltung nutzt ihr eigenes Rechtemodell: Das Root-Objekt `SecuritySystem` ist das geschuetzte Objekt, jede Aktion (`SecurityAction`) hat ein Recht `SECURITY_<AKTION>`. Pruefung und Protokollierung uebernimmt der `AccessGuard`.

| Rolle | Inhalt |
|---|---|
| `Security GroupMaintainer` | `GROUP_READ`, `GROUP_MEMBER_ADD`, `GROUP_MEMBER_REMOVE`; Permission-Ziel ist jeweils die konkrete Gruppe |
| `Security Administrator` | Marker `SECURITY_ADMIN`, Rolle `Security GroupMaintainer` und alle uebrigen Aktionsrechte am Root-Objekt `SecuritySystem`; Administrator-Fallback fuer Gruppenaktionen |

Regeln:

- Ohne Login: `NotAuthenticatedException`; ohne Recht: `AccessDeniedException`; bei offenem Passwortwechsel: `PasswordChangeRequiredException`.
- Offen sind nur `login`, `logout`, `currentLogin`; `changeOwnPassword` verlangt Login und das alte Passwort.
- Lesen ist gefiltert: ohne `USER_READ` sieht man nur das eigene Konto; Gruppen-Lesezugriff ist zielbezogen, sodass nur eigene Gruppen oder Gruppen mit einer passenden Permission sichtbar sind. Ohne `AUTHORITY_READ` sieht man keine Rechte/Rollen. Eigene Berechtigungen sind immer abfragbar, fremde brauchen `PERMISSION_READ`.
- Keine Rechteausweitung: Wer nicht Administrator ist, darf nur Rechte vergeben, entziehen oder ueber Rollen/Gruppen veraendern, die er auf dem Ziel selbst besitzt (`PrivilegeEscalationException`).
- Systemobjekte (Administrator- und GroupMaintainer-Rolle, Seed-Administrator) sind unveraenderlich bzw. nicht loeschbar (`SystemObjectProtectedException`). Die Systemrollen werden bei jedem Start abgeglichen (`SecuritySeeder`).
- Mutationen und Pruefungen laufen unter einer Lese-/Schreibsperre.
- Jede schreibende Use-Case-Operation und das Seeding laufen zusaetzlich innerhalb des `UnitOfWorkPort`. Die In-Memory-Implementierung stellt bei Fehlern Entity-Zustaende, Beziehungen, ID-Sequenzen, SecuredObject-Registrierungen und transaktionale Audit-Eintraege gemeinsam wieder her. Denial-/Failure-Audits werden ausserhalb dieser Fachaenderungstransaktion persistiert. Sitzungsaenderungen sind weiterhin unabhaengige Laufzeit-Seiteneffekte.
- Beim Soft Delete einer Gruppe werden Permissions auf das Gruppenziel entfernt und das Gruppenobjekt aus der Registry ausgetragen. Bei Rechten und Rollen bleiben Zuweisungen/Kompositionen gespeichert, entfalten fuer deaktivierte Objekte aber keine Autorisierungswirkung.

## Tests

Die Tests laufen mit JUnit 5 und Mockito (nur Test-Scope; zur Laufzeit gibt es keine Dependencies). Der Verify-Workflow prueft bei Pull Requests und auf `main` Standardtests, PostgreSQL-18-Integrationstests und den Restore-Rehearsal. Fuer einen manuellen Lauf auf einem Release-Please-PR die Branch im Eingabefeld `ref` angeben. Die Standard-Suite laeuft lokal mit:

```powershell
mvn test
```

Unit-Tests sind je Klasse isoliert (Ports und Policies per Mockito gemockt, keine geteilten Testdaten). `SecurityIntegrationTest` prueft die echte Verdrahtung ueber `SecurityAssembly` (mit schnellem Test-Hasher). `UseCaseProtectionTest` stellt per Reflection sicher, dass keine neue Use-Case-Methode ohne Login nutzbar ist. `InMemoryUnitOfWorkTest` prueft Commit und Rollback inklusive geteilter Domain-Objekte, Beziehungen, Registry und ID-Sequenzen. Die PostgreSQL-CI-Suite testet Persistenz, CLI-Prozessintegration und Restore-Rehearsal; der getaggte Release wird mit denselben Gates erneut geprueft.

## Architektur

Abhaengigkeiten zeigen nur nach innen: `adapters`/`bootstrap` -> `application` -> `ports` -> `domain`.

| Package (`de.oopexpert.security`) | Inhalt |
|---|---|
| `domain.model` | Entitaeten (`User`, `Group`, `Role`, `Right`, `Permission`, `SecuredObject`, `LoginSession`), typisierte IDs, Exceptions |
| `domain.service` | Fachlogik (`AuthorizationPolicy`, `AdministrationPolicy`, `SecurityAccessPolicy`, Hierarchie-Resolver, `UserValidation`) |
| `ports.inbound` | Use Case `SecurityUseCase`, Command-Records und Views |
| `ports.outbound` | Schnittstellen fuer Repositories, Transaktionsgrenze (`UnitOfWorkPort`), Sitzung, Passwort-Hashing, ID-Erzeugung, Audit und Uhr |
| `application` | `SecurityApplicationService`, `AccessGuard`, `SecuritySeeder`; schreibt innerhalb der Unit of Work |
| `adapters.outbound.inmemory` | In-Memory-Repositories, transaktionale `InMemoryUnitOfWork`, `Pbkdf2PasswordHasher` |
| `adapters.outbound.postgres` | PostgreSQL-JDBC-Adapter `PostgresSecurityStore` fuer Repositories, IDs, Resolver und Unit of Work |
| `adapters.outbound.system` | `SystemClock`, `SystemLoggerAudit` |
| `adapters.inbound.cli` | Interaktive CLI (`SecurityCli`) |
| `bootstrap` | Verdrahtung (`SecurityAssembly`, `SecurityConfig`), Einstieg (`SecurityBootstrap`), `SecurityDemo` |

### Persistenz- und Transaktionsvertraege

Standardmaessig verwendet die Bibliothek In-Memory-Speicher. Fuer PostgreSQL-Persistenz kann der Consumer eine PostgreSQL-`DataSource` uebergeben. Der PostgreSQL-Treiber wird nicht als Runtime-Dependency mitgebracht und muss von der Anwendung bereitgestellt werden:

```java
SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
        .withDataSource(postgresDataSource, businessObjectResolver));
```

`PostgresSecurityStore` verwaltet seine `sec_*`-Tabellen einschliesslich `sec_cli_sessions`, Login-Fehlversuchen, Sperren, Audit-Ereignissen und Versionsmarker `sec_schema_version`. Eine leere, kollisionsfreie PostgreSQL-Datenbank wird mit Schema-Version 4 initialisiert. Gueltige Schemas der Versionen 1 bis 3 werden unter dem Advisory-Lock transaktional migriert; Version 3 fuegt einen Index auf `sec_cli_sessions.user_id` fuer den gezielten Widerruf von Benutzersitzungen hinzu, Version 4 die Tabelle `sec_audit_events`. Bei einem vorhandenen Schema prueft der Adapter Tabellen und Spalten sowie die erwarteten PostgreSQL-Typen und -Laengen, `NOT NULL`-Eigenschaften, Primaerschluessel und den Singleton-Check des Versionsmarkers. Ein Schema, das diese Struktur nicht erfuellt, ein vorhandener `sec_*`-Bestand ohne Versionsmarker sowie unbekannte oder nicht unterstuetzte Versionen werden abgelehnt; bei dieser Ablehnung werden vorhandene Tabellen und Daten nicht repariert oder veraendert. Es gibt keine automatische Uebernahme unversionierter Bestaende. Schema-Initialisierung und Migration laufen in einer Transaktion; parallele Starter werden serialisiert.

Vor einem Bibliotheks-Upgrade ist ein konsistentes Backup der vom Adapter verwalteten Tabellen einschliesslich Versionsmarker anzulegen. Mit PostgreSQL-Werkzeugen kann das z. B. als benannte Sicherung erfolgen (Verbindungsparameter ueber die ueblichen `PGHOST`/`PGUSER`/`PGDATABASE`-Variablen setzen): `pg_dump --format=custom --no-owner --no-acl --table='sec_*' --table=security_login_attempt_id_seq --file=security-before-upgrade.dump`. Die folgende ausfuehrbare Restore-Probe erzeugt synthetische Daten und temporaere Quell-/Restore-Datenbanken innerhalb der mitgelieferten lokalen PostgreSQL-18-Test-Compose-Instanz:

```powershell
scripts\postgres-restore-rehearsal.ps1
```

Der Rehearsal fuehrt ein echtes `pg_dump`/`pg_restore` aus, prueft Schema-Version 4, geladene Benutzer-/Berechtigungsdaten und einen Login-Pfad. Er weist ausserdem nach, dass ein im Backup enthaltenes CLI-Token nach dem Restore-Cleanup nicht mehr gueltig ist. Bei Erfolg erscheint `RESTORE_REHEARSAL_OK`; Fehler liefern einen nicht erfolgreichen Maven-Exitcode. Der Ablauf akzeptiert ausschliesslich den lokalen Testcontainer `security-postgres-test-v18` auf Host-Port 55433 mit PostgreSQL 18 und verbindet sich vor jeder Datenbankerstellung mit dessen festem Test-DB-Namen `security_it`. Er verwendet nicht `SECURITY_POSTGRES_URL` und loescht oder veraendert weder `security_it` noch andere bestehende Datenbanken. Nur die pro Lauf neu erzeugten Datenbanken `restore_src_<zufall>` und `restore_dst_<zufall>` werden im `finally`-Pfad entfernt; Backup-Dateien werden ebenfalls bereinigt. Testpasswoerter und Token werden nicht ausgegeben.

Der PostgreSQL-18-Testdienst verwendet Container `security-postgres-test-v18`, ein eigenes Docker-Volume und Host-Port 55433. Start: `docker compose -f docker-compose.postgres-test.yml up -d`.

Diese Restore-Probe ist ein reproduzierbarer Nachweis des dokumentierten Ablaufs, kein Backup-Scheduler und kein Produktions-Backup. Die bestehende `PostgresSecurityIntegrationTest`-Suite leert vor jedem Fall das `public`-Schema der konfigurierten Testdatenbank und ist **nicht** Quelle oder Ziel der Restore-Probe. Ein abgebrochener Versions-Upgrade wird transaktional zurückgerollt. Für einen tatsächlichen Restore müssen Quell- und Zielbestand eine unterstützte Schema-Version enthalten; der Adapter repariert oder übernimmt keine unversionierten Altbestände. `sec_cli_sessions` enthält vertrauliche gehashte Tokens. Tokens aus einem Backup könnten zwischen Backup und Restore widerrufen worden sein und würden sonst wieder gültig: vor dem Wiederanlauf der Anwendung deshalb `DELETE FROM sec_cli_sessions;` ausführen. Externe Business-Objekte liegen außerhalb dieses Backups und müssen durch die einbettende Anwendung wiederhergestellt werden. Audit-Ausgaben gehören nicht zum PostgreSQL-Schema und werden nicht durch dessen Transaktionen zurückgerollt.

Audit-Ereignisse werden ueber einen synchronen, internen `AuditEventPublisher` an Logger und Persistenz-Listener gesendet. Der PostgreSQL-Listener speichert fachliche `SUCCESS`/`ALLOWED`-Ereignisse in derselben Unit of Work wie die Fachaenderung; ein Rollback nimmt beide zurueck. `DENIED`- und `FAILURE`-Ereignisse werden unabhaengig persistiert und bei offener Fachtransaktion bis nach Commit oder Rollback vorgemerkt. Das `SystemLoggerAudit` bleibt ein unabhaengiger Listener. Die Tabelle `sec_audit_events` gehoert zum Schema Version 4. Audit-Zeilen enthalten Zeitpunkt, Principal, Aktion, Ziel und Ergebnis, jedoch keine Passwoerter oder Token-Geheimnisse. Audit-Abfragen sind nicht Teil der Use-Case-API; Zugriff und Aufbewahrung liegen in der Verantwortung des Datenbank-/Anwendungsbetreibers.

Login-Sperren werden anhand der stabilen Benutzer-ID gezaehlt. Standardmaessig fuehren fuenf falsche Passwoerter in einem gleitenden 15-Minuten-Fenster zu 15 Minuten Sperre. `SecurityConfig.withLoginFailureThreshold(int)`, `withLoginFailureWindow(Duration)` und `withLoginLockoutDuration(Duration)` konfigurieren diese Werte. PostgreSQL-Assemblies teilen den Zustand ueber Tabellen; In-Memory-Zustand gilt fuer die Lebensdauer der Assembly. Unbekannte Benutzernamen werden nicht gespeichert, und unbekannte bzw. gesperrte Konten verwenden einen Dummy-Hash und dieselbe generische Login-Fehlermeldung. Die Sperre schuetzt pro Konto; die Bibliothek zaehlt keine Client-IP-Adressen.

Die getrennte lokale PostgreSQL-18-Testinstanz mit `docker compose -f docker-compose.postgres-test.yml up -d` starten. Sie verwendet Container `security-postgres-test-v18`, Port 55433 und das Volume `security-postgres-test-data-v18`. Integrationstests und Restore-Rehearsal gemeinsam ausfuehren:

```powershell
mvn clean verify '-Dsecurity.postgres.tests=true' '-Dsecurity.postgres.restore.rehearsal=true'
```

Die Integrationstests leeren vor jedem Fall das `public`-Schema der konfigurierten Testdatenbank; verwende dafuer ausschliesslich die mitgelieferte lokale Testdatenbank. URL, Benutzer und Passwort sind ueber `SECURITY_POSTGRES_URL`, `SECURITY_POSTGRES_USER` und `SECURITY_POSTGRES_PASSWORD` konfigurierbar. Testcontainer mit `docker compose -f docker-compose.postgres-test.yml down` stoppen.

Die In-Memory-Repositories bleiben die Referenz fuer die fachliche Semantik:

- Benutzer und Permissions bleiben physisch gespeichert, bis sie explizit geloescht werden. `findAll()` der Permission-Repository liefert auch Zuweisungen mit inzwischen deaktivierten Subjects oder Authorities.
- Gruppen, Rechte und Rollen werden soft-deaktiviert. Normale ID-, Namens- und Listenabfragen sowie die Autorisierungsaufloesung liefern bzw. verwenden nur aktive Objekte. Beim Deaktivieren einer Gruppe werden Permissions auf deren Gruppen-Ziel entfernt und das Gruppen-SecuredObject aus der Registry ausgetragen. Bei Recht/Rolle bleiben Permissions und Kompositionsbeziehungen gespeichert; deaktivierte Objekte entfalten keine Wirkung.
- Beziehungen zwischen Gruppen, Rollen und Berechtigungen muessen beim Laden auf die kanonischen Entity-Instanzen derselben Repository-Instanz zeigen. Wertegleiche, separat rekonstruierte Objekte genuegen nicht, da Domain-Beziehungen und die In-Memory-Adapter mit Entity-Identitaet arbeiten.
- `SecuredObjectId` ist die stabile Referenz fuer Ziele. Beim Initialisieren sind das `SecuritySystem`-Root und alle aktiven Gruppen in der Resolver-Registry zu registrieren; Soft-Delete-Gruppen duerfen dort nicht aufloesbar sein. Der PostgreSQL-Adapter stellt diese internen Registrierungen in `sec_targets` wieder her; externe Business-Objekte werden weiterhin ausschliesslich vom Consumer-Resolver geladen.
- Alle schreibenden Service-Aktionen und das Seeding muessen innerhalb `UnitOfWorkPort.execute(...)` ausgefuehrt werden. Bei `RuntimeException` oder `Error` wird der gesamte persistierte Zustand zurueckgesetzt. Verschachtelte Aufrufe teilen die aeussere Transaktion; ein fehlgeschlagener innerer Aufruf markiert sie rollback-only, auch falls der Fehler gefangen wird. Schreibzugriffe ausserhalb der Unit of Work sind nicht transaktional.
- Erfolgs-Audits innerhalb einer Schreiboperation werden in derselben Unit of Work wie Fachdaten persistiert. Bei Rollback wird auch der Audit-Eintrag zurueckgerollt. Denied-/Failure-Audits verwenden eine unabhaengige Audit-Transaktion; aus einer offenen Fachaenderungstransaktion werden sie bis nach deren Commit oder Rollback vorgemerkt. Logger-Listener sind unabhaengige externe Seiteneffekte. Session-Aenderungen sind nicht Teil der Datenbanktransaktion.

Weitere Backends koennen durch Implementierung der Repository-, `SecuredObjectResolverPort`- und `UnitOfWorkPort`-Vertraege sowie Verdrahtung in `SecurityAssembly` ergaenzt werden.

## Mitwirken

Beitraege sind willkommen. Fuer Merge-Requests muessen Standardtests und die PostgreSQL-18-Integrationstests bestehen. Bitte dabei beachten:

- Keine Runtime-Abhaengigkeiten hinzufuegen; Test-Abhaengigkeiten bleiben im Test-Scope.
- Java-Level bleibt 17
- Fuer neue Fachlogik Unit-Testfaelle in der passenden Testklasse ergaenzen
- Die Architekturregeln (Abhaengigkeiten nur nach innen) einhalten

## Lizenz

MIT; siehe [LICENSE](LICENSE).
