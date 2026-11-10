# JSON-API-Vertrag: `web-admin`

## Zweck, Geltung und Quellenstand

Dieses Dokument definiert den HTTP/JSON-Vertrag fuer die unabhaengige React-Anwendung `../web-admin/` im funktionalen Endzustand der Phasen 0 bis 3. Sie ist ein Workspace-Geschwister des Bibliotheks-Repos `security/` und vom statischen `../showcase/` getrennt. Es deckt die browserrelevanten `SecurityUseCase`-Operationen aus `stories.md` ab. `revokeUserCliSessions`, `getRolesAsMap` und nicht vorhandene Bibliotheksoperationen sind bewusst nicht enthalten.

Der Vertrag ist eine Adapter-API, keine neue Bibliotheks-API: HTTP-Handler uebersetzen Request-DTOs in vorhandene Commands/IDs, rufen synchron `SecurityUseCase` auf und serialisieren ausschliesslich Views/Ergebnisse. Rechte, gefilterte Lesezugriffe, Validierungen und Ablehnungen bleiben Sache der Bibliothek. Der Vertrag folgt `design.md`: Java-17-`HttpServer`, gleich-origin statische React-App, Loopback-only, InMemory-Runtime, HttpOnly-Sessioncookie, Synchronizer-CSRF und Reset durch Austausch der Runtime.

**Gepruefter Stand:** `SecurityUseCase`, alle in diesem Vertrag referenzierten Commands, die Views `UserView`, `GroupView`, `RightView`, `RoleView`, `PermissionView`, `SecuredObjectView`, `LoginSessionView`, die ID-Typen und `SecuredObject` wurden fuer ihre Felder/Signaturen geprueft. In `SecurityUseCase` steht `getPermittedSecuredObjects` auf `Class<? extends SecuredObject>` und `registerSecuredObject` nimmt ein `SecuredObject`; daraus folgt keine generische HTTP-Objekterzeugung. Reset, Bootstrap-Nonce, CSRF-Index, Login-Tokenausgabe und HTTP-Fehlerabbildung sind Web-Adaptermechanik und keine geprueften `SecurityUseCase`-Methoden.

**Nicht geprueft / vor Implementierung zu verifizieren:** die vollstaendige Exception-Matrix je einzelner Use-Case-Methode, genaue fachliche Fehlertexte und alle konkreten `SecuredObject`-Business-Typen, welche die Web-Composition-Root an einen `BusinessObjectResolverPort` anbinden wird. Daher sind unten HTTP-Abbildungen als stabiler Adaptervertrag und nicht als bereits vorhandene Bibliotheks-HTTP-Semantik gekennzeichnet. Die Business-Objekt-Allowlist muss in der Implementierung aus einer konkreten Demo-Objektquelle festgelegt und darf nicht aus beliebigen Client-Angaben erzeugt werden.

## Gemeinsame HTTP-Regeln

- Basis ist `/api/v1`. JSON ist UTF-8 (`Content-Type: application/json`); Antworten enthalten `Cache-Control: no-store`. Statische Frontenddateien liegen ausserhalb dieses API-Pfads.
- Requests/Antworten verwenden JSON `camelCase`. IDs werden im JSON als positive JSON-Zahlen abgebildet, die zugleich sichere JavaScript-Integer sein muessen (`1..2^53-1`); groessere oder nicht ganzzahlige Werte werden mit 400 abgelehnt. Die HTTP-Schicht konstruiert daraus die typisierten Bibliotheks-IDs. Keine ID aus einem Client darf direkt als unvalidierter Domaintyp behandelt werden.
- `SubjectId` ist `{ "type": "USER"|"GROUP", "value": number }`; `AuthorityId` ist `{ "type": "RIGHT"|"ROLE", "value": number }`. Enum-Werte entsprechen den Java-Enums. `SecuredObjectId` ist `{ "id": number, "typeId": string }`. `UserId`, `GroupId`, `RightId`, `RoleId` und `PermissionId` sind in Commands/View-Feldern jeweils numerische Werte.
- Unbekannte Request-Felder werden abgelehnt (400), anstatt stillschweigend ignoriert zu werden. Bodies haben eine begrenzte Groesse; konkrete Grenzwerte fuer Body, Header und Executor gehoeren in die Serverkonfiguration, nicht in die Bibliothek. Ungueltiges JSON, falsche Typen, fehlende Pflichtfelder, ungueltige ID-Kodierung und nicht erlaubte Content-Types ergeben Fehler vor dem Use-Case-Aufruf.
- Alle schreibenden HTTP-Methoden, einschliesslich Login, Logout, Passwortwechsel und Reset, brauchen einen exakt passenden `Origin` (Scheme/Host/Port) und einen gueltigen CSRF-Header. Fehlender `Origin` wird abgelehnt; kein Referer-Fallback und kein CORS. `SameSite=Strict` ist kein Ersatz fuer diese Pruefungen.
- Authentifizierte Requests lesen das opaque Auth-Cookie serverseitig und binden per `withAuthenticatedSession(token)` eine Session nur fuer den synchronen Request-Scope. Vor/nach dem Scope werden ThreadLocal und Token-Threadkontext bereinigt, auch bei Fehlern. Request-Kontext wird niemals an Async-Arbeit weitergereicht.
- Keine Response, HTML-Seite, URL, Fehlerbeschreibung oder Logzeile darf Auth-Token, Passwort, Passwort-Hash oder Bootstrap-Nonce enthalten. Loginfehler sind neutral. Cookies: Auth-Cookie `HttpOnly; SameSite=Strict; Path=/`, ohne `Domain`, ohne `Max-Age`/`Expires` (Browser-Session-Cookie); `Secure` sofern HTTPS. Serverseitige Tokenlebensdauer acht Stunden. Bootstrap-Cookie ebenso `SameSite=Strict; Path=/`, kein Authentifizierungscredential und kurzlebig. Cookie-Namen (Vorschlag: `WEB_ADMIN_SESSION`, `WEB_ADMIN_BOOTSTRAP`) sind Implementierungsdetails und muessen konsistent im Frontend/Server gesetzt werden.
- Reads liefern nur die vom Use Case autorisierten/gefilterten Daten. Insbesondere darf der Adapter bei `getUsers`, `getGroups`, Permissions oder permitted targets nicht durch Repository-Zugriff Vollstaendigkeit herstellen.

### Standardfehlerhuelle

Jede Fehlerantwort hat feste Form und niemals Stacktrace, Exception-Klasse/Message, Passwort oder Token:

```json
{
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Die Eingaben konnten nicht verarbeitet werden.",
    "fieldErrors": { "username": "Ungueltige Eingabe." },
    "requestId": "opaque-correlation-id"
  }
}
```

`fieldErrors` ist optional und nur bei validierungsbezogenem Fehler vorhanden; Servertexte duerfen keine Geheimnisse oder interne Zustandsdetails enthaellen. `requestId` ist fuer Korrelation, nicht als Berechtigungsnachweis. Vorgeschlagene Zuordnung: `400 VALIDATION_FAILED` fuer `ValidationException` oder ungueltiges DTO; `401 NOT_AUTHENTICATED` fuer fehlende/ungueltige/abgelaufene Sitzung; `403 ACCESS_DENIED` fuer `AccessDeniedException` und `PrivilegeEscalationException`; `404 NOT_FOUND` fuer fehlendes einzelnes Objekt; `409 CONFLICT` fuer fachliche Konflikte/Systemschutz/letzten Admin/duplizierte oder bereits registrierte Objekte; `413 REQUEST_TOO_LARGE`; `415 UNSUPPORTED_MEDIA_TYPE`; `503 RESET_PENDING` waehrend die Runtime den Reset abschliesst. Unbekannte Fehler werden `500 INTERNAL_ERROR` mit neutralem Text. Login-Credentialsfehler werden einheitlich als `401 LOGIN_FAILED` ausgegeben; CSRF- oder Originfehler als `403 REQUEST_REJECTED` (kein Use-Case-Aufruf). Der exakte Status fuer nicht gepruefte Bibliotheksfehler muss beim Implementieren gegen die konkrete Exception-Matrix bestaetigt werden.

Eine negative Berechtigungsentscheidung aus `hasPermission` ist **kein HTTP-Fehler**: sie ist `200` mit `allowed:false`. Ein verweigerter Zugriff auf die Abfrage selbst bleibt z.B. `403 ACCESS_DENIED`.

## Authentifizierung und Bootstrap (Phase 0)

### `GET /api/v1/auth/bootstrap`

Anonym; gleich-origin. Generiert/rotiert einen kryptographisch zufaelligen, einmaligen, kurzlebigen Bootstrap-Nonce, setzt ihn als nicht authentifizierendes Cookie und liefert den Nonce fuer den initialen Login-POST. Cookie/Nonce duerfen nicht in Logs oder URLs landen. Der Nonce wird beim Login verbraucht.

`200`:
```json
{ "csrfToken": "bootstrap-nonce" }
```

`csrfToken` ist kein Session-Token; React haelt ihn nur fluechtig im Arbeitsspeicher. Endpoint ist kein Login und liefert keine Benutzerdaten.

### `POST /api/v1/auth/login`

Vorbedingung: gleicher Origin, Bootstrap-Cookie und `X-CSRF-Token` mit identischem Bootstrap-Nonce; der Nonce wird einmalig verbraucht. Request:
```json
{ "username": "security_admin", "password": "..." }
```

Felder entsprechen `LoginCommand(username, password)`. Bei Erfolg wird serverseitig ein acht Stunden gueltiges Session-Token ausgestellt, nur gehasht registriert, als HttpOnly-Cookie gesetzt und **nicht** im JSON zurueckgegeben. Login erzeugt einen neuen Session-CSRF-Wert, speichert serverseitig nur dessen Hash zum Token-Hash, rotiert/loescht den Bootstrap-Cookie und liefert:

`200`:
```json
{
  "login": { "userId": 12, "username": "security_admin", "loginTimestamp": 1790000000000 },
  "csrfToken": "session-csrf-secret"
}
```

`login` entspricht `LoginSessionView`. **Bekannte Schnittstellengrenze:** `LoginSessionView` enthaelt kein `passwordChangeRequired`. Ein zusaetzlicher sofortiger Aufruf von `getUser(login.userId)` ist keine Loesung: `UserGroupHandler.getUser` ruft `guard.principal()` auf und wirft bei ausstehendem Pflichtwechsel `PasswordChangeRequiredException`, bevor ein `UserView` zurueckgegeben werden kann. Die HTTP-API darf deshalb kein Flag aus dem Loginergebnis erfinden. Nach Login fragt die UI `GET /users/{userId}` ab: Erfolgreiche `200 UserView`-Antwort zeigt den normalen Zugriff (Flag `false`); `403 PASSWORD_CHANGE_REQUIRED` leitet in den Pflichtwechselmodus. Das ist eine bibliotheksbasierte Feststellung durch geschuetzten Use Case und benoetigt keine neue Use-Case-Methode.

Bei falschem User/Passwort dieselbe neutrale `401 LOGIN_FAILED`-Antwort. Kein Teilhinweis, ob Benutzername bekannt war. Passwortwechselpflicht hindert andere fachliche Use Cases wie in der Bibliothek; ausschliesslich `currentLogin`, `logout` und `changeOwnPassword` bleiben gemass Projektregeln nutzbar.

### `GET /api/v1/auth/current`

Mit oder ohne Sessioncookie; read-only. Bei gueltiger Anmeldung `200`:
```json
{
  "login": { "userId": 12, "username": "security_admin", "loginTimestamp": 1790000000000 },
  "csrfToken": "session-csrf-secret"
}
```

`login` ist `currentLogin()` (`LoginSessionView`). Session-CSRF wird nur fuer authentifizierte Sitzung aus dem serverseitigen Web-Index ausgegeben. Ein neuer Aufruf rotiert oder invalidiert keine zuvor ausgegebenen Werte: mehrere Browser-Tabs duerfen ihre CSRF-Werte bis zum Ablauf der Session gueltig verwenden. Der Server speichert nur Hashes, begrenzt die Werte pro Session und weist weitere Bootstrap-Aufrufe bei erreichter Grenze ab, statt bestehende Werte zu verdraengen. Ohne gueltige Sitzung `200 { "login": null }`; kein Cookie-Token wird reflektiert. Ein Passwortwechselstatus ist hier nicht enthalten; nach Start/Reload der UI wird mit `GET /users/{login.userId}` geprueft, ob die Bibliothek `UserView` liefert oder mit `403 PASSWORD_CHANGE_REQUIRED` den Pflichtwechsel blockiert. Bei Login-Reset-Pending wird keine alte Runtime abgefragt und `503 RESET_PENDING` gegeben.

### `POST /api/v1/auth/logout`

Authentifiziert, gleicher Origin und Session-CSRF. Leerer JSON-Body `{}`. Widerruft genau das Cookie-Token ueber `SessionTokenPort.revoke`, entfernt den Web-CSRF-Eintrag, loescht Auth-Cookie und raeumt Request-Threadkontext. Andere Browser-Sitzungen bleiben aktiv. `204 No Content` und Cookie-Loeschheader; doppelte/abgelaufene Logout-Anfragen koennen als `204` idempotent beantwortet werden, ohne geschuetzte Daten offenzulegen. Der Frontend-CSRF-Wert wird verworfen.

### `POST /api/v1/auth/password`

Authentifizierter Request + Session-CSRF. Request entspricht `ChangeOwnPasswordCommand`:
```json
{ "oldPassword": "...", "newPassword": "..." }
```

`204 No Content` bei Erfolg. Bibliotheksvalidierung (mindestens acht Zeichen, nicht leer; altes Passwort korrekt) entscheidet. Fehler z.B. `400 VALIDATION_FAILED`, ohne Passwortwerte in Feldfehlern/Diagnose. Nach Erfolg bleibt dasselbe Browser-Token gueltig; der anschliessende Aufruf `GET /users/{login.userId}` liefert wieder `200 UserView` mit `passwordChangeRequired:false`. Passwoerter werden nach Verarbeitung nicht weiter gehalten und nie protokolliert.

## Allgemeine JSON-Ressourcen (Phasen 1–2)

Alle Routen unten, ausser explizit als anonym gekennzeichnet, verlangen Auth-Cookie. Alle POST/PATCH/DELETE-Methoden benoetigen Session-CSRF und Origin. Mit Passwortwechselpflicht antworten geschuetzte Use Cases mit `403 PASSWORD_CHANGE_REQUIRED` (Adaptercode; aus `PasswordChangeRequiredException`), Passwort-Endpoint bleibt verfuegbar. IDs in Pfaden sind positive Dezimalwerte. Fuer optionale Views gibt eine fehlende Einzelressource `404 NOT_FOUND`; Listen sind JSON-Arrays.

### Benutzer (WA-3)

| Methode und Route | Body | Erfolgsantwort / Use Case |
|---|---|---|
| `GET /users` | – | `200 UserView[]`, `getUsers()` |
| `GET /users/{userId}` | – | `200 UserView`, `getUser(UserId)`; `404` bei `Optional.empty()` |
| `POST /users` | `{ "username": string, "password": string }` | `201 UserView`, `createUser(CreateUserCommand)` |
| `PUT /users/{userId}` | `{ "username": string, "newPassword": string|null }` | `200 UserView`, `updateUser(UpdateUserCommand)`; null/abwesendes `newPassword` bedeutet kein Passwortwechsel gemaess Adapter-Mapping auf `UpdateUserCommand` |
| `DELETE /users/{userId}` | leer | `204`, `deleteUser(UserId)` |

Response `UserView`: `{ "id": number, "name": string, "passwordChangeRequired": boolean }`. Niemals Passwort oder Hash. Create- und Update-Commands sind geprueft; fuer Update muss die HTTP-zu-Command-Regel `newPassword`-Abwesenheit als `null` abbilden. Benutzername ist nicht leer, nach Trim max. 30 Zeichen; Passwort bei Erstellung mindestens acht Zeichen und nicht leer. Bibliotheksregeln zu Duplikat, System-Admin und letztem Administrator werden nicht vorab durch UI/HTTP ersetzt.

### Gruppen und Mitgliedschaften (WA-4)

| Methode und Route | Body | Erfolgsantwort / Use Case |
|---|---|---|
| `GET /groups` | – | `200 GroupView[]`, `getGroups()` |
| `GET /groups/{groupId}` | – | `200 GroupView`, `getGroup(GroupId)`; `404` bei leer |
| `POST /groups` | `{ "name": string }` | `201 GroupView`, `createGroup(CreateGroupCommand)` |
| `PATCH /groups/{groupId}` | `{ "name": string }` | `200 GroupView`, `renameGroup(RenameGroupCommand)` |
| `DELETE /groups/{groupId}` | leer | `204`, `deleteGroup(DeleteGroupCommand)` |
| `PUT /groups/{groupId}/members/{subjectType}/{subjectId}` | leer | `204`, `addMember(AddMemberCommand)` |
| `DELETE /groups/{groupId}/members/{subjectType}/{subjectId}` | leer | `204`, `removeMember(RemoveMemberCommand)` |

`subjectType` ist exakt `USER` oder `GROUP`; `subjectId` wird als `SubjectId(type,value)` gemappt. `GroupView`: `{ "id": number, "name": string, "members": SubjectId[] }`; Mitglieder sind echte View-Daten, keine im Adapter berechnete Liste. Gruppenname nicht leer, nach Trim max. 30 Zeichen. Zyklusverbot, Berechtigungspruefung und Schutz des letzten Administrators kommen aus der Bibliothek.

### Rechte und Rollen (WA-5)

**Rechte**

| Methode und Route | Body | Erfolgsantwort / Use Case |
|---|---|---|
| `GET /rights` | – | `200 RightView[]`, `getRights()` |
| `GET /rights/{rightId}` | – | `200 RightView`, `getRight(RightId)`; `404` bei leer |
| `POST /rights` | `{ "name": string }` | `201 RightView`, `createRight(CreateRightCommand)` |
| `PATCH /rights/{rightId}` | `{ "name": string }` | `200 RightView`, `renameRight(RenameRightCommand)` |
| `DELETE /rights/{rightId}` | leer | `204`, `deleteRight(DeleteRightCommand)` |

`RightView`: `{ "id": number, "name": string }`. Autoritaet fuer API-Eingaben/Antwortbeziehungen ist `{ "type":"RIGHT", "value": id }` (nicht ein separates View-Feld). Rechtname nicht leer, getrimmt maximal 100 Zeichen.

**Rollen**

| Methode und Route | Body | Erfolgsantwort / Use Case |
|---|---|---|
| `GET /roles` | – | `200 RoleView[]`, `getRoles()` |
| `GET /roles/{roleId}` | – | `200 RoleView`, `getRole(RoleId)`; `404` bei leer |
| `POST /roles` | `{ "name": string }` | `201 RoleView`, `createRole(CreateRoleCommand)` |
| `PATCH /roles/{roleId}` | `{ "name": string }` | `200 RoleView`, `renameRole(RenameRoleCommand)` |
| `DELETE /roles/{roleId}` | leer | `204`, `deleteRole(DeleteRoleCommand)` |
| `PUT /roles/{roleId}/authorities/{authorityType}/{authorityId}` | leer | `204`, `addRightToRole(AddRightToRoleCommand)` |
| `DELETE /roles/{roleId}/authorities/{authorityType}/{authorityId}` | leer | `204`, `removeRightFromRole(RemoveRightFromRoleCommand)` |

`authorityType` ist exakt `RIGHT` oder `ROLE`; so werden sowohl Rechte als auch enthaltene Rollen abgebildet. Der Pfad wird zu `AuthorityId(type,value)` in `AddRightToRoleCommand` bzw. `RemoveRightFromRoleCommand` gemappt. `RoleView`: `{ "id": number, "name": string, "containedRights": AuthorityId[] }`. `containedRights` ist per Command/Use-Case ein Set von AuthorityIds und kann Rollen enthalten, nicht nur `RIGHT`. Namensvalidierung nicht leer, getrimmt maximal 100 Zeichen. Systemrollen, Rechteausweitung und letztes Admin-Recht bleiben vollstaendig bibliotheksgeschuetzt. Keine eigene `getRolesAsMap`-Route.

### Geschuetzte Objekte und Permission-Mutationen (WA-6)

| Methode und Route | Body | Erfolgsantwort / Use Case |
|---|---|---|
| `POST /secured-objects` | `{ "id": number, "typeId": string }` | `204`, `registerSecuredObject(RegisterSecuredObjectCommand)` |
| `DELETE /secured-objects/{typeId}/{objectId}` | leer | `204`, `unregisterSecuredObject(UnregisterSecuredObjectCommand)` |
| `POST /permissions` | `{ "subject": SubjectId, "authority": AuthorityId, "target": SecuredObjectId }` | `201 PermissionView`, `grantPermission(GrantPermissionCommand)` |
| `DELETE /permissions/{permissionId}` | leer | `204`, `revokePermission(PermissionId)` |

`PermissionView`: `{ "id": number, "subjectId": SubjectId, "authorityId": AuthorityId, "target": SecuredObjectId }`. Keine extra CRUD-Endpunkte fuer Permission, da Bibliothek nur Grant/Revoke anbietet.

**Objekt-Registrierung ist absichtlich kein beliebiges Instanziieren:** `RegisterSecuredObjectCommand` braucht ein echtes `SecuredObject`, waehrend die ID allein kein solches Objekt erzeugt. Request-`typeId`/`id` ist nur eine Referenz; der Adapter muss sie gegen eine serverseitig konfigurierte, typisierte Demo-Objekt-Allowlist und den `BusinessObjectResolverPort` aufloesen und das kanonische Objekt an den Command geben. Unbekanntes oder nicht aufloesbares Objekt wird abgelehnt (404 oder 400 entsprechend Adapterfehler), niemals als Client-generierter Platzhalter registriert. Die konkreten Business-Typen sind im geprueften Vertrag nicht festgelegt. Bibliothekseigene `SecuritySystem`-/`Group`-Targets koennen nur dann direkt registriert werden, wenn der konkrete Commandpfad/Resolver sie erlaubt; nicht als freie Web-Objekte voraussetzen.

Die Listenansicht kann registrierte Ziel-IDs nicht aus `getPermittedSecuredObjects` ableiten, da diese Abfrage Autoritaet und Subjekt voraussetzt. Falls die UI eine Auswahl registrierbarer Demo-Objekte benoetigt, darf Implementierung eine separate, nur aus der festen serverseitigen Demo-Katalog-Allowlist erzeugte Route `GET /secured-objects/catalog` (Response `{ "items": [{"id":number,"typeId":string,"label":string}] }`) anbieten. Das ist kein `SecurityUseCase` und darf keine Repositories oder versteckte Vollzugriffe exponieren; im Vertrag als Adapter-Discovery optional markiert.

## Lokaler Auditverlauf (WA-9)

Der Auditverlauf ist eine **Web-Admin-eigene, fluechtige Lesefunktion** und keine neue Bibliotheks- oder `SecurityUseCase`-Operation. Er zeigt nur Ereignisse, die der Web-Admin-Audit-Sink waehrend der aktuellen Runtime empfangen und in seinem begrenzten Arbeitsspeicherverlauf behalten hat. Das ist kein vollstaendiges oder transaktional garantiertes Audit-Ledger: ein Ereignis kann vor dem Commit veroeffentlicht und spaeter fachlich zurueckgerollt werden. Der Verlauf wird beim Runtime-Reset verworfen und beim Prozessende verloren. Es gibt keine Objekt-Diffs, Suche, Filter oder Export.

Nur ein angemeldeter Security-Administrator darf die Route abrufen. Die Autorisierung erfolgt anhand der gebundenen Bibliotheks-Session, des Admin-Rechts und `hasPermission` auf dem Root-Target. Der HTTP-Handler nutzt `SecurityUseCase` und den Web-Admin-Query-Service; er liest keine Security-Repositories oder Bibliotheks-Adapter direkt. Loopback-Bindung ist zusaetzliche Begrenzung, kein Ersatz fuer Autorisierung.

### `GET /api/v1/audit-events?cursor=…`

Authentifiziert, Session-CSRF ist fuer GET nicht erforderlich. Die feste Seitengroesse betraegt hoechstens 20; ein Limit-Parameter ist nicht vorgesehen. Unbekannte, doppelte oder ungueltige Parameter sowie ungueltige Cursor werden mit `400` abgelehnt. Die Reihenfolge ist `timestamp` absteigend, bei gleichen Zeitstempeln nach einer internen monotonen Empfangssequenz absteigend. Der opaque Cursor bindet Runtime-Generation, Snapshot-Obergrenze und letzte Sortierposition, sodass spaeter eintreffende Events die laufende Seitenfolge nicht verschieben. Interne Sequenz und Cursorinhalt werden nicht als Eventfelder ausgegeben. Ein auf 10.000 Ereignisse begrenzter Ringpuffer verwirft jeweils die aeltesten Events.

`200`:
```json
{
  "items": [
    { "timestamp": 1790000000000, "principal": "security_admin", "action": "Benutzer erstellen", "target": "Benutzerkonto", "outcome": "Erfolgreich" }
  ],
  "nextCursor": "opaque-cursor-or-null"
}
```

Die Antwort enthaelt `items` und `nextCursor`; `nextCursor` ist am Ende `null`. Eventfelder `timestamp`, `principal`, `action`, `target` und `outcome` sind lesbare Anzeigen (Zeitstempel numerisch, fehlender Principal als „Nicht angemeldet“); rohe Ziel-IDs oder interne Sequenzen werden nicht ausgegeben. Die History erfasst veroeffentlichte Ereignisse des zusaetzlichen Web-Admin-Audit-Sinks, nicht commit-verifizierte Ledger-Eintraege: Ereignisse koennen vor einem spaeter zurueckgerollten Commit eintreffen. Keine Passwoerter, Tokens, Cookies, CSRF-Werte, Hashes oder Request-Bodies werden aufgenommen oder ausgegeben. Reset verwirft die History zusammen mit der alten Runtime-Generation.

## Berechtigungsabfragen (WA-7)

Abfrageeingaben werden als Query-Parameter kodiert: `subjectType`, `subjectId`, `authorityType`, `authorityId`, `targetTypeId`, `targetId`. Subject-/Authority-Typen entsprechen exakt den zuvor genannten Enums. Ungueltige oder fehlende Tuple-Felder sind 400. Aufrufrechte und Ergebnisfilterung bleiben Bibliotheksentscheidungen.

| Methode und Route | Eingaben | Antwort / Use Case |
|---|---|---|
| `GET /permissions/one` | `subjectType, subjectId, authorityType, authorityId, targetTypeId, targetId` | `200 { "permission": PermissionView|null }`, `getPermission(...)` |
| `GET /permissions` | `subjectType, subjectId` | `200 PermissionView[]`, `getPermissions(SubjectId)` |
| `GET /permissions/effective` | `subjectType, subjectId` | `200 PermissionView[]`, `getEffectivePermissions(SubjectId)` |
| `GET /permissions/check` | alle Tuple-Parameter wie `/permissions/one` | `200 { "allowed": boolean }`, `hasPermission(...)` |
| `GET /permitted-secured-objects` | `subjectType, subjectId, authorityType, authorityId, objectType` | `200 SecuredObjectView[]`, `getPermittedSecuredObjects(subject, authority, registeredClass)` |
| `GET /users-with-authority` | `authorityType, authorityId, targetTypeId, targetId` | `200 UserView[]`, `getUsersWithAuthority(authority,target)` |

`SecuredObjectView` ist nur `{ "id": SecuredObjectId }` in Java-Recordform; im JSON wird die ID ohne Record-Wrapper als `{ "id": number, "typeId": string }` ausgegeben. `objectType` muss einem serverseitigen Registry-Eintrag fuer eine `Class<? extends SecuredObject>` entsprechen. Der konkrete Klassennamen/Typ-Identifier ist kein Client-gesteuerter Java-Class-Load; nur konfigurierte Typkennungen sind erlaubt. Konkrete `objectType`-Allowlist wurde noch nicht fachlich/technisch im Quellcode fuer das Web festgelegt.

Das Vorhandensein einer `PermissionView` aus `/permissions/one` bedeutet direkte Permission fuer genau dieses Tupel; `null` bedeutet keine gefundene Permission, nicht „Abfrage verboten“. `/permissions/effective` muss die echte Bibliotheksliste liefern; HTTP/React berechnet keine Gruppen-/Rollenvererbung nach. `/permissions/check` liefert `allowed:false` als normales Ergebnis. Ein `403` signalisiert dagegen, dass die Bibliothek die Abfrage nicht erlaubt hat. `getPermittedSecuredObjects` ist die Bibliotheksfilterung und darf nicht durch vorheriges Voll-Listing ersetzt werden.

## Reset und asynchroner HTTP-Ablauf (WA-8)

Reset ist keine `SecurityUseCase`-Methode. Er ist eine lokale Web-Runtime-Orchestrierung gemass Design. Er verlangt bestehende Session, gueltiges Session-CSRF, same-origin, Loopback-Anfrage und ausdrueckliche Bestaetigung. Adminstatus wird serverseitig in der gebundenen alten Assembly ueber `currentLogin()`, `getRights()` nach `SECURITY_ADMIN` und `hasPermission(current.userId, adminRight.authorityId(), rootTarget)` ermittelt; weder UI-Rolle noch Username genuegen.

### `POST /api/v1/admin/reset`

Request:
```json
{ "confirm": true }
```

Jeder andere Wert als `true` wird `400 RESET_CONFIRMATION_REQUIRED`. Origin/CSRF/Adminpruefung und Laufzeit-Admission werden vor Annahme durchgefuehrt. Bei Annahme wird die Generation auf `RESET_PENDING` gesetzt, neue Requests erhalten ohne Assemblyzugriff `503 RESET_PENDING`, eine zweite Resetanforderung wird mit `409 RESET_ALREADY_PENDING` abgewiesen. Bereits zugelassene Request-Leases duerfen abschliessen; Reset-Controller wartet bis diese beendet sind. Es gibt keinen Lock-Upgrade-Versuch innerhalb des Requests.

`202 Accepted`:
```json
{ "operationId": "unguessbarer-opaque-id", "status": "PENDING" }
```

Der `operationId` ist kein Session- oder CSRF-Token, wird nur fuer Statusabfrage verwendet und hat kurze Ablaufzeit. Der Reset-POST loescht nicht sofort das Cookie, da derselbe Request sonst nicht sicher den asynchronen Abschluss nachverfolgen kann. Keine Initialpasswortausgabe in dieser oder einer API-Antwort.

### `GET /api/v1/admin/reset/{operationId}`

Read-only Statusabfrage auf Lifecycle-Steuerung, nicht auf alter/neuer `SecurityUseCase`-Runtime. Erfordert keinen Auth-Cookie (der wird nach Erfolg ungueltig), ist nur loopback/gleicher Origin erreichbar; kein CORS. Operations-ID muss zufaellig/unguessbar und kurzlebig sein.

Waehrend Aufbau/Drain `200 { "status":"PENDING" }` (Frontend kann mit begrenztem Backoff erneut pollen). Bei erfolgreichem Commit liefert der erste Statusabruf `200 { "status":"COMPLETED","loginRequired":true }` und loescht den Initiator-Auth-Cookie sowie Browser-CSRF-Zustand (Session-CSRF wird serverseitig mit der alten Generation verworfen). UI kehrt zum Login zurueck; Bootstrap fuer Login wird anschliessend ueber `/auth/bootstrap` angefordert. Keine Resetantwort enthaelt das neue Initialpasswort: neues zufaelliges Passwort wird genau einmal nach erfolgreichem Runtime-Aufbau ausschliesslich ueber `System.console()` ausgegeben, zusammen mit klar erkennbarem Seed-Admin-Benutzernamen. Die Web-API kann es weder anzeigen noch erneut abfragen.

Bei Buildfehler wird keine neue Runtime publiziert, keine Passwortausgabe/Erfolg gemeldet und der alte Zustand inklusive Sessions wieder ACTIVE. Bei Fehler der lokalen Passwortausgabe gilt ebenso: Runtime und Token bleiben alt und aktiv; der Statusabruf behaelt das Initiator-Cookie. Der Status lautet `200 { "status":"CREDENTIAL_OUTPUT_FAILED","loginRequired":false,"error": { "code":"RESET_CREDENTIAL_OUTPUT_FAILED","message":"Der Neustart wurde abgebrochen; der bisherige Zustand bleibt aktiv, aber das Initialpasswort konnte nicht ausgegeben werden." } }`. Ein Teil der Konsolenausgabe kann vor einem Schreibfehler bereits sichtbar geworden sein; Konsolenausgabe ist nicht atomar. Status wird nach kurzem Zeitraum geloescht und darf nicht dauerhaft/history exposed werden. Alte Cookies sind nach erfolgreichem Swap unwirksam; neue Requests fordern Login.

Der asynchrone Statusvertrag ist ein Vorschlag fuer HTTP-Transport der im Design beschriebenen seriellen Reset-Steuerung. Die konkrete RuntimeCoordinator-API, Operation-ID-Verwahrung und Zeitpunkt der Cookie-Loeschung gehoeren zur Web-Implementierung, nicht zur Bibliothek.

## Phasen- und Use-Case-Abdeckung

| Phase / Story | Abgedeckte Funktion |
|---|---|
| Phase 0 / WA-1 | Bootstrap-/Cookie-/CSRF- und synchroner Request-Kontext in allen API-Routen |
| Phase 0 / WA-2 | `/auth/bootstrap`, `/auth/login`, `/auth/current`, `/auth/logout`, `/auth/password` |
| Phase 1 / WA-3 | Users CRUD |
| Phase 1 / WA-4 | Groups CRUD und Mitgliedschaft add/remove |
| Phase 1 / WA-5 | Rights/Roles CRUD; Rollen-Rechte-Mutationen |
| Phase 2 / WA-6 | secured object register/unregister, Permission grant/revoke |
| Phase 2 / WA-7 | Einzel-/direkte/effektive Permission, Permission check, permitted objects, users by authority |
| Phase 3 / WA-8 | standardisierte Fehler, Fluessigkeitshinweise im UI; authentifizierter Reset POST + Statuspolling |

## Umsetzungshinweise / Grenzen

1. DTO-Mapping gehoert in `../web-admin/server/.../adapters/inbound/http`; Request-Orchestrierung/Fehlerabbildung in `application`; `SecurityUseCase`, Commands/Views und Domain bleiben die fachliche Quelle. Keine HTTP-Handler-Imports von Repositories, Domain-Entities oder InMemory-Adaptern.
2. `DELETE`-Mutationen ohne Rueckgabe werden mit `204` beantwortet und erst nach normalem Use-Case-Ende bestaetigt. Create-Routen liefern das konkrete View, wo das Use Case es zurueckgibt; Objektregistrierung/Permission-Delete ohne View liefern `204`.
3. Fachlich optionale Abfrageergebnisse sind vom Transportfehler klar getrennt: `getPermission` gibt `200` mit `permission:null`; einzelne User/Group/Right/Role liefern `404`, wenn `Optional.empty()`.
4. Kein API-Endpunkt fuer Startpasswort; kein Passwort-Hash, kein Bearbeiten fremder Passwoerter (User-Update ist die bestehende `updateUser`-Faehigkeit, aber die konkrete produktfachliche Passwort-Update-Semantik wird von WA-3 nicht als Passwort-UI gefordert und muss gesondert gegen `SecurityApplicationService`/Command ausgewertet werden). Diese Spezifikation inkludiert `newPassword` im vorhandenen `UpdateUserCommand`, damit der vorhandene Command-Feldbestand nicht verschwiegen wird; die UI kann es weglassen/null setzen, wenn sie nur den Benutzernamen bearbeitet.
5. IDs in `GroupView.members` und `RoleView.containedRights` sind typed IDs mit Type-Tag. Die JSON-Kodierung muss tags erhalten, damit Gruppen als Subjekt und Rollen als Authority eindeutig bleiben.
6. API soll gegen echte `SecurityAssembly`-Integration getestet werden: Auth- und CSRF-Sequenzen, Nutzer-/Gruppen-/Rollen-Mutationen, Systemschutz/letzter Admin/Rechteausweitung, gefilterte Abfragen, Session-Isolation und Reset-Races. Diese Dokumentaufgabe hat keinen Code geaendert und fuehrt keine Tests aus.
