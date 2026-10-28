# security

Java-17-Bibliothek zur Verwaltung von Benutzern, Gruppen, Rollen und Rechten, inklusive interaktiver Kommandozeile (CLI).

- Keine externen Abhaengigkeiten (nur JDK)
- Hexagonale Architektur (Ports and Adapters)
- Passwoerter werden ausschliesslich gehasht gespeichert (PBKDF2, 600.000 Iterationen, automatischer Rehash beim Login)
- Selbstabsicherung: Die Verwaltung schuetzt sich mit dem eigenen Rechtemodell (siehe unten)
- Maven-Koordinaten: `de.oopexpert.security:security:0.0.1-SNAPSHOT`

## Funktionen

- **Benutzer**: anlegen, aendern, loeschen, abfragen
- **Gruppen**: anlegen, Mitglieder (Benutzer oder andere Gruppen) hinzufuegen und entfernen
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

Beim ersten Start wird der Administrator `security_admin` angelegt. Sein Initialpasswort wird zufaellig erzeugt und beim Start der CLI einmalig ausgegeben (`SecurityAssembly.initialAdminPassword()`). Alternativ legt die Umgebungsvariable `SECURITY_ADMIN_PASSWORD` (bzw. `SecurityConfig.withInitialAdminPassword`) es fest. Es gibt kein festes Standardpasswort. Beim ersten Login muss das Passwort per `passwd <altes> <neues>` geaendert werden; bis dahin ist jede andere Aktion gesperrt.

### CLI-Befehle

```
users | groups | rights | roles
create-user <name> <password>
update-user <userId> <name> [password]
delete-user <userId>
create-group <name>
add-member <groupId> <user|group> <memberId>
remove-member <groupId> <user|group> <memberId>
create-right <name>
create-role <name>
add-right <roleId> <right|role> <authorityId>
remove-right <roleId> <right|role> <authorityId>
grant <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
revoke <permissionId>
permissions <user|group> <subjectId>
effective <user|group> <subjectId>
check <user|group> <subjectId> <right|role> <authorityId> [targetId targetType]
login <username> <password>
passwd <altes-passwort> <neues-passwort>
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

Ein vollstaendiges Beispiel steht in `SecurityDemo`.

## Selbstabsicherung

Die Verwaltung nutzt ihr eigenes Rechtemodell: Das Root-Objekt `SecuritySystem` ist das geschuetzte Objekt, jede Aktion (`SecurityAction`) hat ein Recht `SECURITY_<AKTION>`. Pruefung und Protokollierung uebernimmt der `AccessGuard`.

| Rolle | Inhalt |
|---|---|
| `Security GroupMaintainer` | `USER_READ`, `GROUP_READ`, `GROUP_CREATE`, `GROUP_MEMBER_ADD`, `GROUP_MEMBER_REMOVE` |
| `Security Administrator` | Marker `SECURITY_ADMIN`, Rolle `Security GroupMaintainer` und alle uebrigen Aktionsrechte (Benutzer, Rechte, Rollen, Berechtigungen) |

Regeln:

- Ohne Login: `NotAuthenticatedException`; ohne Recht: `AccessDeniedException`; bei offenem Passwortwechsel: `PasswordChangeRequiredException`.
- Offen sind nur `login`, `logout`, `currentLogin`; `changeOwnPassword` verlangt Login und das alte Passwort.
- Lesen ist gefiltert: ohne `USER_READ`/`GROUP_READ`/`AUTHORITY_READ` sieht man nur das eigene Konto, die eigenen Gruppen und keine Rechte/Rollen. Eigene Berechtigungen sind immer abfragbar, fremde brauchen `PERMISSION_READ`.
- Keine Rechteausweitung: Wer nicht Administrator ist, darf nur Rechte vergeben, entziehen oder ueber Rollen/Gruppen veraendern, die er auf dem Ziel selbst besitzt (`PrivilegeEscalationException`).
- Systemobjekte (Administrator- und GroupMaintainer-Rolle, Seed-Administrator) sind unveraenderlich bzw. nicht loeschbar (`SystemObjectProtectedException`). Die Systemrollen werden bei jedem Start abgeglichen (`SecuritySeeder`).
- Mutationen und Pruefungen laufen unter einer Lese-/Schreibsperre.

## Tests

Die Tests laufen mit JUnit 5 und Mockito (nur Test-Scope; zur Laufzeit gibt es keine Dependencies):

```powershell
mvn test
```

Unit-Tests sind je Klasse isoliert (Ports und Policies per Mockito gemockt, keine geteilten Testdaten). `SecurityIntegrationTest` prueft die echte Verdrahtung ueber `SecurityAssembly` (mit schnellem Test-Hasher). `UseCaseProtectionTest` stellt per Reflection sicher, dass keine neue Use-Case-Methode ohne Login nutzbar ist.

## Architektur

Abhaengigkeiten zeigen nur nach innen: `adapters`/`bootstrap` -> `application` -> `ports` -> `domain`.

| Package (`de.oopexpert.security`) | Inhalt |
|---|---|
| `domain.model` | Entitaeten (`User`, `Group`, `Role`, `Right`, `Permission`, `SecuredObject`, `LoginSession`), typisierte IDs, Exceptions |
| `domain.service` | Fachlogik (`AuthorizationPolicy`, `AdministrationPolicy`, `SecurityAccessPolicy`, Hierarchie-Resolver, `UserValidation`) |
| `ports.inbound` | Use Case `SecurityUseCase`, Command-Records und Views |
| `ports.outbound` | Schnittstellen fuer Persistenz, Sitzung, Passwort-Hashing, ID-Erzeugung, Audit und Uhr |
| `application` | `SecurityApplicationService`, `AccessGuard`, `SecuritySeeder` |
| `adapters.outbound.inmemory` | In-Memory-Repositories, `Pbkdf2PasswordHasher` |
| `adapters.outbound.system` | `SystemClock`, `SystemLoggerAudit` |
| `adapters.inbound.cli` | Interaktive CLI (`SecurityCli`) |
| `bootstrap` | Verdrahtung (`SecurityAssembly`, `SecurityConfig`), Einstieg (`SecurityBootstrap`), `SecurityDemo` |

Eine andere Persistenz (z. B. Datenbank) wird durch Implementierung der `*Port`-Interfaces und Verdrahtung in `SecurityAssembly` ergaenzt.

## Mitwirken

Beitraege sind willkommen. Bitte dabei beachten:

- Keine externen Abhaengigkeiten hinzufuegen
- Java-Level bleibt 17
- Fuer neue Fachlogik Unit-Testfaelle in der passenden Testklasse ergaenzen
- Die Architekturregeln (Abhaengigkeiten nur nach innen) einhalten

## Lizenz

Noch nicht festgelegt.
