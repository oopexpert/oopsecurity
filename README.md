# security

Java-17-Bibliothek zur Verwaltung von Benutzern, Gruppen, Rollen und Rechten, inklusive interaktiver Kommandozeile (CLI).

- Keine externen Abhaengigkeiten (nur JDK)
- Hexagonale Architektur (Ports and Adapters)
- Passwoerter werden ausschliesslich gehasht gespeichert (PBKDF2, 600.000 Iterationen, automatischer Rehash beim Login)
- Selbstabsicherung: Die Verwaltung schuetzt sich mit dem eigenen Rechtemodell (siehe unten)
- Maven-Koordinaten: `de.oopexpert.security:security:0.0.1-SNAPSHOT`

## Funktionen

- **Benutzer**: anlegen, aendern, loeschen, abfragen
- **Gruppen**: anlegen, umbenennen, soft-deaktivieren und Mitglieder (Benutzer oder andere Gruppen) hinzufuegen/entfernen
- **Rechte und Rollen**: Rechte definieren, Rollen aus Rechten und anderen Rollen zusammensetzen
- **Berechtigungen**: Rollen oder Rechte an Benutzer oder Gruppen auf einem geschuetzten Objekt vergeben und entziehen
- **Pruefung**: direkte und effektive Berechtigungen (inkl. Vererbung ueber Gruppen- und Rollenhierarchien)
- **Anmeldung**: Login, Logout, aktuelle Sitzung und Passwortwechsel (`changeOwnPassword`)
- **Administrator-Schutz**: Der letzte Administrator kann weder geloescht werden noch sein Admin-Recht verlieren (auch nicht durch Gruppen- oder Rollenaenderungen)
- **Selbstabsicherung**: Jede Verwaltungsoperation prueft Anmeldung und Recht; Entscheidungen und Logins werden protokolliert (`System.Logger` `de.oopexpert.security.audit`)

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
security.cmd --json config set-context local jdbc:postgresql://localhost:55432/security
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
help | quit
```

Ohne Anmeldung sind nur `login`, `logout` und `whoami` nutzbar.

## Verwendung als Bibliothek

```java
SecurityAssembly assembly = SecurityAssembly.create();
SecurityUseCase useCase = assembly.useCase();

String initial = assembly.initialAdminPassword().orElseThrow();
useCase.login(new LoginCommand(SecurityDefaults.ADMIN_USERNAME, initial));
useCase.changeOwnPassword(new ChangeOwnPasswordCommand(initial, "ein-neues-passwort"));

UserView alice = useCase.createUser(new CreateUserCommand("alice", "secret123"));
GroupView team = useCase.createGroup(new CreateGroupCommand("team"));
useCase.addMember(new AddMemberCommand(team.id(), alice.subjectId()));

RightView read = useCase.createRight(new CreateRightCommand("READ"));
RoleView reader = useCase.createRole(new CreateRoleCommand("Reader"));
useCase.addRightToRole(new AddRightToRoleCommand(reader.id(), read.authorityId()));

useCase.grantPermission(new GrantPermissionCommand(
        team.subjectId(), reader.authorityId(), assembly.rootTarget()));

boolean permitted = useCase.hasPermission(
        alice.subjectId(), read.authorityId(), assembly.rootTarget());
// permitted == true
```

Der Use Case liefert unveraenderliche Views (`UserView`, `GroupView`, `RoleView`, `RightView`, `PermissionView`); Passwort-Hashes und veraenderliche Domain-Objekte verlassen die Anwendung nicht. Die Sitzung gilt je Thread (`ThreadLocal`).

Gruppen koennen selbst Permission-Ziele sein. Eine GroupMaintainer-Permission wird auf der konkreten Gruppe vergeben, z. B. als `new SecuredObjectId(team.id().value(), Group.class.getName())`; dadurch gilt sie nur fuer diese Gruppe. Der Group-Maintainer benoetigt passende `GROUP_MEMBER_ADD`, `GROUP_MEMBER_REMOVE` bzw. `GROUP_READ`-Rechte fuer die jeweilige Gruppe.

Fuer eigene Business-Objekte implementiert die nutzende Anwendung `BusinessObjectResolverPort` und liefert dort die kanonische Live-Instanz fuer eine stabile `SecuredObjectId`. Ein Objekt muss dem Security-System pro Prozessstart als Berechtigungsziel registriert werden; der Resolver allein schaltet es nicht frei. Der Resolver ist zustandslos bzw. unabhaengig vom Security-Register und kann dieselbe Business-ID nach einem Assembly-Neustart erneut aufloesen:

```java
BusinessObjectResolverPort businessObjects = id -> businessRepository.findById(id)
        .map(BusinessSecuredObject.class::cast);

SecurityAssembly assembly = SecurityAssembly.create(SecurityConfig.defaults()
        .withBusinessObjectResolver(businessObjects));
```

Der Resolver ist fuer die Existenz und das Laden der Business-Entitaet zustaendig. `registerSecuredObject`/`unregisterSecuredObject` markieren nur, ob deren ID als Sicherheitsziel freigegeben ist; das Sicherheitsmodul speichert oder loescht die Business-Entitaet nicht. Der Resolver muss seine `typeId`/ID-Abbildung ueber Neustarts stabil halten und beim Registrieren eine passende kanonische Instanz liefern. Fehlende Business-Objekte muessen als `Optional.empty()` aufgeloest werden. `SecuritySystem` und Gruppen werden intern vom Security-System aufgeloest.

Ein vollstaendiges Beispiel steht in `SecurityDemo`.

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
- Jede schreibende Use-Case-Operation und das Seeding laufen zusaetzlich innerhalb des `UnitOfWorkPort`. Die In-Memory-Implementierung stellt bei Fehlern Entity-Zustaende, Beziehungen, ID-Sequenzen und SecuredObject-Registrierungen wieder her. Audit-Ereignisse und Sitzungsaenderungen sind davon unabhaengige Laufzeit-Seiteneffekte.
- Beim Soft Delete einer Gruppe werden Permissions auf das Gruppenziel entfernt und das Gruppenobjekt aus der Registry ausgetragen. Bei Rechten und Rollen bleiben Zuweisungen/Kompositionen gespeichert, entfalten fuer deaktivierte Objekte aber keine Autorisierungswirkung.

## Tests

Die Tests laufen mit JUnit 5 und Mockito (nur Test-Scope; zur Laufzeit gibt es keine Dependencies). Mit `-Dsecurity.postgres.tests=true` werden zusaetzlich die echten PostgreSQL-Integrationstests ausgefuehrt:

```powershell
mvn test
```

Unit-Tests sind je Klasse isoliert (Ports und Policies per Mockito gemockt, keine geteilten Testdaten). `SecurityIntegrationTest` prueft die echte Verdrahtung ueber `SecurityAssembly` (mit schnellem Test-Hasher). `UseCaseProtectionTest` stellt per Reflection sicher, dass keine neue Use-Case-Methode ohne Login nutzbar ist. `InMemoryUnitOfWorkTest` prueft Commit und Rollback inklusive geteilter Domain-Objekte, Beziehungen, Registry und ID-Sequenzen.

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

`PostgresSecurityStore` legt beim Erzeugen ein kleines PostgreSQL-Schema an (`sec_users`, `sec_groups`, `sec_rights`, `sec_roles`, `sec_permissions` und Beziehungstabellen). Schema-Migrationen sind noch nicht vorgesehen. Lokale Testdatenbank mit `docker compose -f docker-compose.postgres-test.yml up -d` starten und die echte PostgreSQL-Integrationssuite mit `mvn -o -Dsecurity.postgres.tests=true -Dtest=PostgresSecurityIntegrationTest test` ausfuehren. Die Tests leeren vor jedem Fall das `public`-Schema der konfigurierten Testdatenbank; verwende dafuer ausschliesslich die mitgelieferte lokale Testdatenbank. URL, Benutzer und Passwort sind ueber `SECURITY_POSTGRES_URL`, `SECURITY_POSTGRES_USER` und `SECURITY_POSTGRES_PASSWORD` konfigurierbar. Testcontainer mit `docker compose -f docker-compose.postgres-test.yml down` stoppen.

Die In-Memory-Repositories bleiben die Referenz fuer die fachliche Semantik:

- Benutzer und Permissions bleiben physisch gespeichert, bis sie explizit geloescht werden. `findAll()` der Permission-Repository liefert auch Zuweisungen mit inzwischen deaktivierten Subjects oder Authorities.
- Gruppen, Rechte und Rollen werden soft-deaktiviert. Normale ID-, Namens- und Listenabfragen sowie die Autorisierungsaufloesung liefern bzw. verwenden nur aktive Objekte. Beim Deaktivieren einer Gruppe werden Permissions auf deren Gruppen-Ziel entfernt und das Gruppen-SecuredObject aus der Registry ausgetragen. Bei Recht/Rolle bleiben Permissions und Kompositionsbeziehungen gespeichert; deaktivierte Objekte entfalten keine Wirkung.
- Beziehungen zwischen Gruppen, Rollen und Berechtigungen muessen beim Laden auf die kanonischen Entity-Instanzen derselben Repository-Instanz zeigen. Wertegleiche, separat rekonstruierte Objekte genuegen nicht, da Domain-Beziehungen und die In-Memory-Adapter mit Entity-Identitaet arbeiten.
- `SecuredObjectId` ist die stabile Referenz fuer Ziele. Beim Initialisieren sind das `SecuritySystem`-Root und alle aktiven Gruppen in der Resolver-Registry zu registrieren; Soft-Delete-Gruppen duerfen dort nicht aufloesbar sein. Der PostgreSQL-Adapter stellt diese internen Registrierungen in `sec_targets` wieder her; externe Business-Objekte werden weiterhin ausschliesslich vom Consumer-Resolver geladen.
- Alle schreibenden Service-Aktionen und das Seeding muessen innerhalb `UnitOfWorkPort.execute(...)` ausgefuehrt werden. Bei `RuntimeException` oder `Error` wird der gesamte persistierte Zustand zurueckgesetzt. Verschachtelte Aufrufe teilen die aeussere Transaktion; ein fehlgeschlagener innerer Aufruf markiert sie rollback-only, auch falls der Fehler gefangen wird. Schreibzugriffe ausserhalb der Unit of Work sind nicht transaktional.
- Audit und Session sind unabhaengige Laufzeit-Seiteneffekte und gehoeren nicht zum transaktionalen Sicherheitsdatenbestand.

Weitere Backends koennen durch Implementierung der Repository-, `SecuredObjectResolverPort`- und `UnitOfWorkPort`-Vertraege sowie Verdrahtung in `SecurityAssembly` ergaenzt werden.

## Mitwirken

Beitraege sind willkommen. Bitte dabei beachten:

- Keine externen Abhaengigkeiten hinzufuegen
- Java-Level bleibt 17
- Fuer neue Fachlogik Unit-Testfaelle in der passenden Testklasse ergaenzen
- Die Architekturregeln (Abhaengigkeiten nur nach innen) einhalten

## Lizenz

Noch nicht festgelegt.
