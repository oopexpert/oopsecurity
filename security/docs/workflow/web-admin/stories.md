# Story-Backlog: Funktionale Web-Verwaltung

## Zweck und Nutzen

Entwicklerinnen, Entwickler und lokale Demo-Nutzer sollen die für eine Browser-Verwaltung sinnvollen Fähigkeiten der Java-Bibliothek praktisch mit echten Bibliotheksentscheidungen erleben können. Die Web-Verwaltung ist eine eigenständige lokale Anwendung mit flüchtigem InMemory-Zustand. Sie bleibt klar vom bestehenden statischen React-Showcase getrennt und ist weder dessen Umbau noch eine produktive Verwaltungsplattform.

Das Backlog beschreibt den vollständigen fachlichen Endzustand in unabhängig lieferbaren Phasen. Es ist ausdrücklich kein Auftrag, alles in einem großen Release umzusetzen. Die Bibliothek und die vorhandene `SecurityUseCase`-Schnittstelle bleiben die maßgebliche Quelle für Authentifizierung, Berechtigungsfilter, Mutationen und Ablehnungen.

## Umfang und fachliche Abdeckung

Der Endzustand soll alle für eine Web-Oberfläche nützlichen Operationen der aktuellen `SecurityUseCase`-Schnittstelle erfahrbar machen: Anmeldung, aktuelle Anmeldung, Passwortwechsel und Abmeldung; Benutzer-, Gruppen-, Mitgliedschafts-, Rollen- und Rechteverwaltung; geschützte Objekte und Berechtigungen; direkte und effektive Berechtigungsabfragen, konkrete Berechtigungsprüfung sowie zulässige Objekte und Benutzer mit einer Autorität. Die Abdeckung verteilt sich auf die Stories und Phasen unten.

Nicht als eigene Web-Funktion vorgesehen sind `revokeUserCliSessions` (CLI-spezifischer Sitzungswiderruf), Audit-Abfragen (keine entsprechende Abfrage in `SecurityUseCase`) und `getRolesAsMap` als reine Hilfs-/Darstellungsvariante der Rollenabfrage. Das bedeutet nicht, dass die zugrunde liegenden Rollen fehlen. PostgreSQL, dauerhafte Speicherung, SSO, externe Identitäten und neue fachliche Use-Case-Funktionen sind ebenfalls außerhalb dieses Backlogs.

## Gemeinsame fachliche und sicherheitsbezogene Leitplanken

- Die Web-Verwaltung verwendet die InMemory-Bibliothek und fiktive lokale Demo-Daten. Prozessende oder Reset verliert Änderungen.
- Die Oberfläche ist ein separates Produkt vom statischen React-Showcase. Sie teilt weder dessen Zustand noch stellt sie dessen Simulationsergebnisse als echte Bibliotheksentscheidungen dar.
- Eine Web-Anfrage darf nie versehentlich den ThreadLocal-Principal einer anderen Anfrage oder eines anderen Nutzers übernehmen. Kontext muss bei Threadwechsel, Thread-Wiederverwendung, Parallelität, Logout und Fehlern korrekt gebunden und bereinigt sein.
- `SecurityAssembly` bietet derzeit `withAuthenticatedSession(token)` und `sessionTokens()` für PostgreSQL; der bestehende Tokenpfad verwendet den PostgreSQL-Store und ist nicht ohne Weiteres eine InMemory-Lösung. `SessionTokenPort` beschreibt derzeit CLI-Sitzungstoken. Das Backlog verlangt eine passende Tokenfähigkeit für InMemory und sichere Web-Anfragen, legt aber keine Adapter-, HTTP-, Cookie- oder Tokenarchitektur fest. Die vorhandene PostgreSQL-Implementierung darf nicht als bereits InMemory-kompatibel vorausgesetzt werden.
- Passwörter und Token sind Geheimnisse: nicht als normale Daten anzeigen, nicht protokollieren und nicht in Fehlermeldungen ausgeben. Es gibt kein festes oder öffentlich bekanntes Standardpasswort.
- Systemobjekte bleiben geschützt, Rechteausweitung wird von der Bibliothek verhindert und der letzte Administrator darf weder gelöscht werden noch sein letztes Administrationsrecht verlieren.
- Fehlgeschlagene oder abgelehnte Aktionen werden nicht als erfolgreich dargestellt. Die UI erfindet keine Berechtigungs-, Vererbungs- oder Validierungsregeln neben der Bibliothek.

## Phasenübersicht und Abhängigkeiten

| Phase | Stories | Ergebnis |
|---|---|---|
| 0 – sichere Grundlage | WA-1, WA-2 | Eigenständige lokale Web-Anwendung, korrekter Sitzungs-/Anfragekontext, sicherer Seed-Admin-Zugang und Passwortwechsel |
| 1 – Verwaltungskern | WA-3, WA-4, WA-5 | Benutzer, Gruppen/Mitgliedschaften sowie Rollen/Rechte mit echten Lese- und Mutationsabläufen |
| 2 – Autorisierung | WA-6, WA-7 | Geschützte Objekte, Berechtigungen und alle sinnvollen Autorisierungsabfragen |
| 3 – wiederholbare Demo | WA-8 | Verständliche Rückmeldungen, Flüchtigkeit und sicherer bestätigter UI-Reset |

WA-1 blockiert alle authentifizierten Stories. WA-2 ist Voraussetzung für die Verwaltung. WA-3 bis WA-5 können nach WA-2 unabhängig und in beliebiger Reihenfolge geliefert werden. WA-6 setzt WA-1 und WA-2 voraus; WA-7 baut auf den dort verfügbaren Objekten und Berechtigungen auf. WA-8 setzt WA-1 und WA-2 voraus; Reset muss vor dem Endzustand alle vorangehenden Bereiche zurücksetzen können.

## Stories

### WA-1 — Lokale Web-Verwaltung und sichere Anfrage-Sitzungsgrenze

**Story-Text:** Als lokale Evaluatorin möchte ich eine eigenständige Web-Verwaltung mit zuverlässigem Sitzungs- und Anfragekontext nutzen, damit ich echte Bibliotheksabläufe bedienen kann, ohne das statische Showcase oder eine produktive Plattform damit zu verwechseln.

**Zweck/Nutzen:** Stellt die sichere, wiederverwendbare Grundlage für alle Browserabläufe her.

**Priorität:** P0, Phase 0; Architektur- und Sicherheitsvoraussetzung für geschützte Web-Funktionen.

**INVEST-Begründung:** Wertvoll und durch Kontextisolation, Authentifizierungszustände und sichtbare Einordnung testbar. Die konkrete Abbildung der Bibliotheks-ThreadLocal-Sitzung auf HTTP-Anfragen ist eine notwendige Abhängigkeit und bleibt eine Architekturentscheidung.

**Akzeptanzkriterien:**

```gherkin
Szenario: Die Web-Verwaltung ist vom statischen Showcase unterscheidbar
  Angenommen, eine Nutzerin öffnet die Web-Verwaltung
  Wenn sie die Anwendung verwendet
  Dann ist diese als lokale, zustandsflüchtige Web-Verwaltung erkennbar
  Und sie wird weder als das statische React-Showcase noch als produktiver Betrieb dargestellt
  Und die angezeigten Verwaltungsentscheidungen stammen aus der Java-Bibliothek

Szenario: Geschützte Anfragen ohne gültige Anmeldung
  Angenommen, einer Anfrage ist kein gültiger angemeldeter Kontext zugeordnet
  Wenn sie eine geschützte Lese- oder Mutationsaktion auslöst
  Dann lehnt die Bibliothek die Aktion als nicht authentifiziert ab
  Und es werden keine geschützten Daten offengelegt und keine Mutation vorgenommen

Szenario: Sitzungen paralleler Nutzer bleiben getrennt
  Angenommen, zwei Browser-Sitzungen sind als unterschiedliche Nutzer angemeldet
  Wenn ihre Anfragen parallel oder auf wiederverwendeten Arbeitsthreads verarbeitet werden
  Dann wird jede Anfrage ausschließlich mit dem zugehörigen Bibliothekskontext verarbeitet
  Und weder Antwort noch Mutation wird der anderen Sitzung zugerechnet

Szenario: Fehler oder Threadwechsel übertragen keinen Principal
  Angenommen, eine Anfrage mit gültigem Nutzerkontext endet erfolgreich oder mit einem Fehler
  Wenn ein Arbeitsthread anschließend eine Anfrage ohne diesen gültigen Kontext verarbeitet
  Dann gilt die Folgeanfrage nicht als durch den vorherigen Nutzer authentifiziert

Szenario: Abmeldung beendet nur die eigene Sitzung
  Angenommen, eine Sitzung ist angemeldet und eine zweite Sitzung ist unabhängig angemeldet
  Wenn die erste Sitzung sich abmeldet
  Dann werden ihre geschützten Folgeaktionen abgelehnt
  Und die zweite Sitzung bleibt davon unberührt

Szenario: InMemory-Token unterstützt Wiederaufnahme einer gültigen Web-Sitzung
  Angenommen, eine Sitzung hat nach erfolgreicher Bibliotheksanmeldung ein gültiges Token erhalten
  Wenn eine spätere Anfrage mit diesem Token innerhalb seiner Gültigkeit eintrifft
  Dann kann die Anfrage dem angemeldeten Bibliothekskontext derselben Sitzung zugeordnet werden
  Und das Token wird weder als sichtbarer UI-Inhalt noch in einer Rückmeldung offengelegt

Szenario: Abgelaufenes oder widerrufenes Token gewährt keinen Zugriff
  Angenommen, ein Sitzungs-Token ist abgelaufen oder widerrufen
  Wenn damit eine geschützte Anfrage gestellt wird
  Dann wird sie nicht authentifiziert behandelt
  Und sie gibt keine geschützten Daten frei und bewirkt keine Mutation
```

**Scope IN:** eigenständige lokale Web-Oberfläche; sichtbare Demo-/Flüchtigkeitskennzeichnung; sicheres, für InMemory geeignetes Sitzungstoken-Verhalten; Bindung und Bereinigung des ThreadLocal-Kontexts pro Anfrage; Sitzungsisolation, Ablauf, Widerruf und Abmeldung aus Nutzersicht.

**Scope OUT:** Festlegung einer konkreten HTTP-, Cookie-, Token- oder Thread-Architektur; Nutzung der bestehenden PostgreSQL-Tokenimplementierung als vermeintliche InMemory-Lösung; verteilte Sitzungen, externe Erreichbarkeit, produktive Härtung oder Änderung des React-Showcases.

**Abhängigkeiten, Randbedingungen und offene Fragen:** Die Fähigkeit muss mit InMemory funktionieren. Zu klären ist durch `@architect`, wie die für CLI gedachten `SessionTokenPort`-Semantiken für eine Web-Anfrage sicher verwendet werden und wie ThreadLocal-Kontext in jedem Anfragepfad gebunden und bereinigt wird. Lokale Erreichbarkeit ist ebenfalls architektonisch abzusichern.

**Hinweise für Architektur, Sicherheit und UX:** `SecurityAssembly.withAuthenticatedSession(token)` und `sessionTokens()` existieren, sind aktuell aber an den PostgreSQL-Store gebunden. `@architect` soll eine passende InMemory-Verdrahtung und deren Anfragelebenszyklus modellieren, ohne aus der CLI-Ausgestaltung eine Webarchitektur abzuleiten. Das P0-Gate ist vor Authentifizierungsimplementierung zu schließen.

### WA-2 — Seed-Administrator anmelden und eigenes Passwort ändern

**Story-Text:** Als lokale Demo-Nutzerin möchte ich mich mit einem sicher bereitgestellten Seed-Administrator-Zugang anmelden und das verpflichtende Erstpasswort ändern, damit nur authentifizierte Personen die Bibliotheksverwaltung bedienen können.

**Zweck/Nutzen:** Eröffnet einen echten Bibliothekszugang ohne festen oder allgemein bekannten Standardzugang.

**Priorität:** P0, Phase 0; nach WA-1.

**INVEST-Begründung:** Ein fokussierter und testbarer Anmelde-/Erstwechselablauf. Die Ausgabe des einmaligen Startpassworts wird als fachliche Annahme definiert; die sichere konkrete Auslieferung bleibt Architektur-/UX-Arbeit.

**Akzeptanzkriterien:**

```gherkin
Szenario: Gültiger Seed-Zugang meldet über die Bibliothek an
  Angenommen, die Nutzerin hat den sicher ausgegebenen Seed-Admin-Benutzernamen und das aktuelle Passwort
  Wenn sie diese Anmeldedaten absendet
  Dann zeigt die Oberfläche die von der Bibliothek bestätigte Anmeldung
  Und sie zeigt den aktuellen angemeldeten Nutzer gemäß Bibliotheksrückgabe

Szenario: Falsche Anmeldedaten melden nicht an
  Angenommen, die Nutzerin ist nicht angemeldet
  Wenn sie ungültige Anmeldedaten absendet
  Dann wird keine angemeldete Sitzung hergestellt
  Und geschützte Funktionen bleiben unzugänglich
  Und die Rückmeldung verrät nicht, welcher einzelne Bestandteil korrekt war

Szenario: Erstlogin erzwingt Passwortwechsel
  Angenommen, der Seed-Administrator hat sein Initialpasswort noch nicht geändert
  Wenn die Anmeldung erfolgreich ist
  Dann verlangt die Oberfläche zuerst den eigenen Passwortwechsel
  Und andere Verwaltungsaktionen bleiben bis zum erfolgreichen Wechsel gesperrt

Szenario: Passwortwechsel prüft altes Passwort und Mindestlänge
  Angenommen, ein Passwortwechsel wird angefordert
  Wenn das alte Passwort falsch oder das neue Passwort kürzer als acht Zeichen ist
  Dann lehnt die Bibliothek die Änderung ab
  Und das bisherige Passwort bleibt gültig

Szenario: Erfolgreicher Passwortwechsel erlaubt die eigenen Bibliotheksrechte
  Angenommen, altes Passwort und ein mindestens acht Zeichen langes neues Passwort sind gültig
  Wenn die Nutzerin den Passwortwechsel bestätigt
  Dann wird die Änderung durch die Bibliothek abgeschlossen
  Und die Erstwechsel-Sperre ist aufgehoben

Szenario: Geheimnisse werden nicht offengelegt
  Angenommen, Anmeldung oder Passwortwechsel wird ausgeführt
  Wenn die Oberfläche Status, Fehler oder Diagnoseinformationen anzeigt
  Dann zeigt oder protokolliert sie weder Passwort noch Passwort-Hash oder Sitzungstoken
```

**Scope IN:** Login, aktueller Anmeldestatus, Logout und Passwortwechsel über die vorhandenen Use Cases; Erstwechsel-Sperre; sicher zugänglicher Seed-Admin-Zugang.

**Scope OUT:** Registrierung beliebiger Konten, Passwort-Recovery anderer Nutzer, SSO, zusätzliche Authentifizierungsfaktoren oder eigene parallele Authentifizierungsregeln.

**Abhängigkeiten, fachliche Randbedingungen und offene Fragen:** WA-1; bestehende Seed- und Passwortregeln; Passwort-Mindestlänge acht Zeichen. **Annahme:** Bei erstmaligem Start und nach bestätigtem Reset wird das zufällig erzeugte Seed-Admin-Passwort genau in einem dafür vorgesehenen lokalen Ausgabefluss einmal angezeigt; danach kann es nicht über die UI wieder angezeigt werden. Keine feste Vorgabe des Passworts.

**Hinweise für Architektur, Sicherheit und UX:** Die vorhandene `SecurityAssembly.initialAdminPassword()` liefert ein Passwort nur dann, wenn der Seed-Admin bei dieser Assembly neu angelegt wurde. `@architect` klärt sichere einmalige Ausgabe, Geheimnisbehandlung und das Zusammenspiel mit der Web-Sitzung; UX weist deutlich auf den verpflichtenden Wechsel hin.

### WA-3 — Benutzer lesen und verwalten

**Story-Text:** Als angemeldete Verwalterin möchte ich Benutzer lesen, anlegen, aktualisieren und löschen, damit ich den tatsächlichen Benutzerbestand mit den Regeln der Bibliothek verwalten kann.

**Zweck/Nutzen:** Erschließt die vollständigen sinnvollen Benutzeroperationen aus `SecurityUseCase`.

**Priorität:** P1, Phase 1; nach WA-2.

**INVEST-Begründung:** Ein zusammenhängender Nutzerbereich mit beobachtbaren Lese- und Mutationsergebnissen. Als eigener Bereich unabhängig von Gruppen- und Rollen-UI lieferbar.

**Akzeptanzkriterien:**

```gherkin
Szenario: Benutzerliste und Benutzerdetail zeigen Bibliotheksrückgaben
  Angenommen, die Nutzerin ist angemeldet und besitzt das erforderliche Leserecht
  Wenn sie die Benutzerliste oder einen einzelnen Benutzer aufruft
  Dann zeigt die Oberfläche nur die von der Bibliothek zurückgegebenen Benutzerinformationen
  Und zeigt weder Passwort noch Passwort-Hash

Szenario: Benutzer wird angelegt oder aktualisiert
  Angenommen, die Nutzerin besitzt die erforderlichen Rechte und die Eingaben sind gültig
  Wenn sie einen Benutzer anlegt oder aktualisiert
  Dann wird die Änderung durch die Bibliothek ausgeführt
  Und die bestätigte Rückgabe oder anschließende Ansicht zeigt den tatsächlichen Zustand

Szenario: Benutzer wird gelöscht
  Angenommen, ein löschbarer Benutzer ist ausgewählt und die Nutzerin besitzt das erforderliche Recht
  Wenn sie das Löschen bestätigt
  Dann wird der Benutzer durch die Bibliothek gelöscht
  Und er erscheint nicht mehr in der anschließenden berechtigten Leseansicht

Szenario: Seed-Admin oder letzter Administrator bleibt geschützt
  Angenommen, die Nutzerin versucht den Seed-Admin oder den letzten Administrator zu löschen
  Wenn die Bibliothek die Löschung ablehnt
  Dann bleibt der Benutzer erhalten
  Und die Oberfläche zeigt die Ablehnung statt eines Erfolgs

Szenario: Unberechtigter oder ungültiger Vorgang verändert nichts
  Angenommen, die Nutzerin ist nicht angemeldet, hat kein erforderliches Recht oder übermittelt ungültige Angaben
  Wenn sie einen Benutzer liest oder mutiert
  Dann folgt das Ergebnis der Bibliotheksentscheidung
  Und eine abgelehnte Mutation wird nicht als erfolgreich dargestellt
```

**Scope IN:** `createUser`, `updateUser`, `deleteUser`, `getUser`, `getUsers`; tatsächliche Validierungs-, Berechtigungs- und Systemschutz-Ergebnisse.

**Scope OUT:** Passwortausgabe, Passwortänderung für andere Nutzer, CLI-Sitzungswiderruf, Bulk-Import und externe Identitäten.

**Abhängigkeiten, Randbedingungen und offene Fragen:** WA-1 und WA-2. Der Seed-Admin und der letzte Administrator sind durch Bibliotheksregeln geschützt. Keine offenen fachlichen Fragen; sichtbare Felder richten sich nach den vorhandenen Commands und Views.

**Hinweise für Architektur, Sicherheit und UX:** Geschützte Ansichten und Mutationen werden nicht durch UI-Rollen ersetzt. Passwortdaten und Hashes bleiben ausgeschlossen.

### WA-4 — Gruppen und Mitgliedschaften verwalten

**Story-Text:** Als angemeldete Verwalterin möchte ich Gruppen und ihre Mitglieder lesen und verwalten, damit ich die tatsächliche Zuordnung von Benutzern zu Gruppen nachvollziehen kann.

**Zweck/Nutzen:** Macht Gruppenzuordnung und deren Schutzregeln praktisch bedienbar.

**Priorität:** P1, Phase 1; nach WA-2.

**INVEST-Begründung:** Fachlich kohärenter Gruppen-/Mitgliedschaftsbereich mit prüfbarem Vorher-/Nachherzustand; unabhängig von Rollen-/Rechtepflege lieferbar.

**Akzeptanzkriterien:**

```gherkin
Szenario: Gruppenliste und Detail spiegeln die Bibliothek
  Angenommen, die Nutzerin besitzt das erforderliche Leserecht
  Wenn sie Gruppenliste oder Gruppendetail aufruft
  Dann zeigt die Oberfläche die von der Bibliothek gelieferten Gruppen und Mitgliedschaften

Szenario: Gruppe erstellen, umbenennen oder löschen
  Angenommen, die Nutzerin besitzt die erforderlichen Rechte
  Wenn sie eine gültige Gruppe erstellt, umbenennt oder eine löschbare Gruppe nach Bestätigung löscht
  Dann entspricht der anschließende Bibliothekszustand der erfolgreich ausgeführten Aktion

Szenario: Mitgliedschaft hinzufügen oder entfernen
  Angenommen, eine Gruppe und ein gültiges Mitglied sind vorhanden
  Wenn die Nutzerin das Mitglied hinzufügt oder entfernt
  Dann wird die Mutation durch die Bibliothek ausgeführt
  Und die anschließende Gruppenansicht zeigt die tatsächliche Mitgliedschaft

Szenario: Systemschutz und Rechteausweitung werden nicht umgangen
  Angenommen, die Nutzerin versucht ein geschütztes Systemobjekt zu löschen oder nicht selbst besessene Gruppeninhalte zu vergeben
  Wenn die Bibliothek die Änderung ablehnt
  Dann bleibt der Zustand unverändert
  Und die UI zeigt keinen Erfolg an

Szenario: Entfernung des letzten Administrators wird abgelehnt
  Angenommen, das Entfernen eines Mitglieds würde dem letzten Administrator sein letztes Administrationsrecht nehmen
  Wenn die Nutzerin die Entfernung ausführt
  Dann lehnt die Bibliothek die Änderung ab
  Und der letzte Administrator behält sein Recht
```

**Scope IN:** `createGroup`, `renameGroup`, `deleteGroup`, `getGroup`, `getGroups`, `addMember`, `removeMember`.

**Scope OUT:** eigene Gruppen-/Rechtehierarchie, fachfremde Bulk-Verwaltung und Änderungen außerhalb der Use Cases.

**Abhängigkeiten, Randbedingungen und offene Fragen:** WA-1 und WA-2. Systemobjekte und letzter Administrator bleiben geschützt; Rechteausweitung entscheidet die Bibliothek.

**Hinweise für Architektur, Sicherheit und UX:** Mitgliederlisten sind Bibliotheksdaten, keine UI-seitig neu berechneten Gruppenzuordnungen. Ablehnungen werden verständlich kenntlich gemacht.

### WA-5 — Rollen und Rechte verwalten

**Story-Text:** Als angemeldete Verwalterin möchte ich Rollen und Rechte lesen und verwalten sowie Rechte Rollen zuordnen, damit ich die tatsächlichen Bausteine der Rechtevergabe nachvollziehen kann.

**Zweck/Nutzen:** Erschließt Rollen-/Rechtepflege inklusive ihrer gegenseitigen Zuordnung.

**Priorität:** P1, Phase 1; nach WA-2.

**INVEST-Begründung:** Ein fachlich zusammenhängender und über Bibliotheksansichten verifizierbarer Bereich. Als eigenständige Phase unabhängig von Benutzer- und Gruppenoberflächen.

**Akzeptanzkriterien:**

```gherkin
Szenario: Rollen und Rechte werden gelesen
  Angenommen, die Nutzerin besitzt das erforderliche Leserecht
  Wenn sie Rollen oder Rechte als Liste oder einzeln aufruft
  Dann zeigt die Oberfläche die entsprechenden Bibliotheksrückgaben

Szenario: Rollen und Rechte werden erstellt, umbenannt oder gelöscht
  Angenommen, die Nutzerin besitzt die erforderlichen Rechte und die Eingaben sind gültig
  Wenn sie eine Rolle oder ein Recht erstellt, umbenennt oder ein löschbares Objekt löscht
  Dann zeigt die anschließende Ansicht den tatsächlichen Bibliothekszustand

Szenario: Recht zu einer Rolle hinzufügen oder daraus entfernen
  Angenommen, eine Rolle und ein Recht sind vorhanden
  Wenn die Nutzerin das Recht hinzufügt oder entfernt
  Dann zeigt die Rollenansicht den von der Bibliothek bestätigten Rolleninhalt

Szenario: Systemrollen und letztes Administrationsrecht bleiben geschützt
  Angenommen, die Nutzerin versucht eine geschützte Systemrolle zu löschen oder dem letzten Administrator sein letztes Administrationsrecht zu entziehen
  Wenn die Bibliothek die Aktion ablehnt
  Dann bleibt der geschützte Zustand erhalten
  Und die Oberfläche stellt keine erfolgreiche Änderung dar

Szenario: Nicht erlaubte Rechteausweitung wird abgelehnt
  Angenommen, eine Nutzerin ohne ausreichende eigene Rechte versucht, nicht selbst besessene Rechte zuzuordnen
  Wenn die Bibliothek die Änderung ablehnt
  Dann bleibt der Rolleninhalt unverändert
```

**Scope IN:** `createRight`, `renameRight`, `deleteRight`, `getRight`, `getRights`, `createRole`, `renameRole`, `deleteRole`, `getRole`, `getRoles`, `addRightToRole`, `removeRightFromRole`.

**Scope OUT:** eigene Rechtehierarchie oder Autorisierungsberechnung; separate Oberfläche für `getRolesAsMap`, da diese Hilfsform keinen zusätzlichen Browsernutzen über die normale Rollenansicht bietet.

**Abhängigkeiten, Randbedingungen und offene Fragen:** WA-1 und WA-2. Systemrollen, Rechteausweitung und letzter Administrator bleiben gemäß Bibliothek geschützt.

**Hinweise für Architektur, Sicherheit und UX:** Die Oberfläche verwendet Rollen-/Rechteansichten als Bibliotheksrückgaben; sie trifft keine eigene Entscheidung darüber, welche Rolle welche UI-Funktion freischaltet.

### WA-6 — Geschützte Objekte und Berechtigungen verwalten

**Story-Text:** Als angemeldete Verwalterin möchte ich geschützte Objekte registrieren und Berechtigungen vergeben oder widerrufen, damit ich reale objektbezogene Autorisierungsabläufe ausführen kann.

**Zweck/Nutzen:** Ermöglicht einen echten End-to-End-Ablauf von Subjekt, Autorität und geschütztem Objekt.

**Priorität:** P2, Phase 2; nach WA-1 und WA-2. Kann parallel zu späteren UI-Ausbaustufen von WA-3 bis WA-5 geplant werden.

**INVEST-Begründung:** Ein eigener fachlicher Ablauf mit konkreten Mutationen und anschließenden prüfbaren Bibliotheksergebnissen.

**Akzeptanzkriterien:**

```gherkin
Szenario: Geschütztes Objekt registrieren und entfernen
  Angenommen, die Nutzerin besitzt das erforderliche Recht und die Objektdaten sind gültig
  Wenn sie ein geschütztes Objekt registriert oder ein entfernbares Objekt abmeldet
  Dann zeigt die Oberfläche den durch die Bibliothek bestätigten Zustand

Szenario: Berechtigung erteilen
  Angenommen, ein gültiges Subjekt, eine Autorität und ein geschütztes Objekt sind vorhanden
  Und die Nutzerin besitzt das erforderliche Recht
  Wenn sie die Berechtigung erteilt
  Dann bestätigt die Oberfläche die Mutation erst nach Bibliothekserfolg
  Und der tatsächliche Berechtigungszustand ist anschließend abfragbar

Szenario: Berechtigung widerrufen
  Angenommen, eine widerrufbare Berechtigung ist vorhanden
  Wenn die Nutzerin sie widerruft
  Dann zeigt die Oberfläche den tatsächlichen Bibliothekszustand nach der Mutation

Szenario: Nicht erlaubte Mutation verändert den Zustand nicht
  Angenommen, die Nutzerin ist nicht angemeldet oder besitzt das erforderliche Recht nicht
  Wenn sie eine geschützte Objekt- oder Berechtigungsmutation ausführt
  Dann lehnt die Bibliothek die Aktion ab
  Und die UI zeigt weder einen Erfolg noch eine vorgetäuschte Zustandsänderung
```

**Scope IN:** `registerSecuredObject`, `unregisterSecuredObject`, `grantPermission`, `revokePermission`.

**Scope OUT:** nicht vorhandene Objekt- oder Berechtigungsarten, eigene Autorisierungsengine und dauerhafte oder externe Objektdatenverwaltung.

**Abhängigkeiten, Randbedingungen und offene Fragen:** WA-1 und WA-2. Objektformen und geeignete Demo-Objekte richten sich nach den unterstützten Bibliotheks-Commands und der Anwendung; keine neuen Use Cases voraussetzen.

**Hinweise für Architektur, Sicherheit und UX:** `@architect` klärt, wie zulässige Demo-Objekte über die vorhandene Integrationsgrenze bereitgestellt werden. UI zeigt die tatsächliche Bibliotheksentscheidung, nicht eine lokale Simulation.

### WA-7 — Berechtigungsansichten und effektive Entscheidungen prüfen

**Story-Text:** Als angemeldete Verwalterin möchte ich direkte und effektive Berechtigungen, konkrete Zugriffsentscheidungen und durch die Bibliothek gefilterte Treffer abfragen, damit ich Berechtigungsfolgen nachvollziehen kann, ohne Vererbung selbst nachzurechnen.

**Zweck/Nutzen:** Erschließt sämtliche nützlichen Lese- und Prüfoperationen für Autorisierungsabläufe.

**Priorität:** P2, Phase 2; nach WA-6 sowie WA-3 bis WA-5 für aussagekräftige Datenauswahl.

**INVEST-Begründung:** Zusammengehöriger Abfragebereich; unabhängige Lieferung von Mutationserfassung, weil er nur bereits vorhandene Bibliothekszustände konsumiert.

**Akzeptanzkriterien:**

```gherkin
Szenario: Einzelne und direkte Berechtigungen abfragen
  Angenommen, die Nutzerin besitzt das erforderliche Leserecht
  Wenn sie die Berechtigung eines Subjekts für eine Autorität und ein Ziel oder dessen Berechtigungen abfragt
  Dann zeigt die Oberfläche die entsprechende Bibliotheksrückgabe

Szenario: Effektive Berechtigungen abfragen
  Angenommen, ein Subjekt hat direkte oder über Gruppen/Rollen wirksame Berechtigungen
  Wenn die Nutzerin effektive Berechtigungen abfragt
  Dann zeigt die Oberfläche ausschließlich das von der Bibliothek gelieferte Ergebnis
  Und berechnet keine Vererbung in der UI nach

Szenario: Konkrete Berechtigungsentscheidung abfragen
  Angenommen, Subjekt, Autorität und geschütztes Objekt sind ausgewählt
  Wenn die Nutzerin die konkrete Berechtigungsprüfung startet
  Dann zeigt die Oberfläche das positive oder negative Ergebnis der Bibliothek für genau diese Kombination

Szenario: Berechtigte Objekte und Nutzer mit Autorität abfragen
  Angenommen, die Nutzerin besitzt das erforderliche Leserecht
  Wenn sie zulässige geschützte Objekte oder Nutzer mit einer Autorität abfragt
  Dann zeigt die Oberfläche die gefilterten Rückgaben der Bibliothek
  Und ergänzt keine selbst berechneten oder ungefilterten Treffer

Szenario: Keine Berechtigung ist nicht dasselbe wie keine Erlaubnis zur Abfrage
  Angenommen, eine Prüfung ergibt keine Berechtigung oder die Nutzerin darf die Abfrage nicht ausführen
  Wenn das Ergebnis angezeigt wird
  Dann unterscheidet die Oberfläche eine negative Zugriffsentscheidung von einer abgelehnten Abfrage
  Und erfindet keine Bibliotheksdetails
```

**Scope IN:** `getPermission`, `getPermissions`, `getEffectivePermissions`, `hasPermission`, `getPermittedSecuredObjects`, `getUsersWithAuthority`.

**Scope OUT:** Audit-Suche oder -Abfragen (in der aktuellen `SecurityUseCase` nicht vorhanden); eigene Rollenvererbungs-, Rechte- oder Filterberechnung.

**Abhängigkeiten, Randbedingungen und offene Fragen:** WA-1, WA-2 und geeignete Datenauswahl aus WA-3 bis WA-6. Die Zugriffsfilter der Bibliothek dürfen nicht durch UI-seitige Vollzugriffe umgangen werden.

**Hinweise für Architektur, Sicherheit und UX:** Eingaben müssen die von den bestehenden Signaturen unterstützten Subjekte, Autoritäten, Objektziele und gegebenenfalls Objekttypen auswählen können. Ergebnis „kein Zugriff“ und Fehler „Abfrage nicht erlaubt“ müssen unterscheidbar sein.

### WA-8 — Bibliotheksrückmeldungen und sicherer UI-Reset

**Story-Text:** Als lokale Demo-Nutzerin möchte ich Fehler und Erfolge wahrheitsgemäß verstehen und den flüchtigen Zustand über eine geschützte Reset-Aktion neu beginnen können, damit ich die Demo wiederholen kann, ohne Datenverlust oder Sicherheit der Sitzungen misszuverstehen.

**Zweck/Nutzen:** Schließt die Bedienbarkeit der vollständigen Demo ab und ermöglicht einen explizit angeforderten frischen Ausgangszustand.

**Priorität:** P1 für Ergebnisrückmeldungen; P2, Phase 3 für bestätigten UI-Reset. Ergebnisrückmeldungen werden mit WA-2 bis WA-7 abgenommen; Reset benötigt WA-1/WA-2.

**INVEST-Begründung:** Rückmeldungen und Reset liefern klar beobachtbaren Nutzerwert. Der Reset ist von einzelnen Verwaltungsbereichen unabhängig, greift aber auf den gesamten Zustand und die Anmeldung zu und ist deshalb als eigener Liefergegenstand abnehmbar.

**Akzeptanzkriterien:**

```gherkin
Szenario: Erfolg wird erst nach Bibliothekserfolg bestätigt
  Angenommen, die Nutzerin führt eine Lese- oder Mutationsaktion aus
  Wenn die Bibliothek ein Ergebnis zurückgibt
  Dann zeigt die Oberfläche dieses Ergebnis zutreffend
  Und bestätigt eine Mutation nicht vor dem tatsächlichen Erfolg

Szenario: Ablehnungen und Validierungsfehler werden nicht als Erfolg dargestellt
  Angenommen, eine Aktion wird wegen Anmeldung, Berechtigung, Validierung, Systemschutz oder Rechteausweitung abgelehnt
  Wenn die Nutzerin das Ergebnis sieht
  Dann wird die zutreffende verständliche Fehlerkategorie angezeigt
  Und keine abgelehnte Mutation als erfolgreich oder zustandsverändernd dargestellt

Szenario: Flüchtigkeit wird sichtbar erklärt
  Angenommen, die Nutzerin betrachtet oder verändert Verwaltungsdaten
  Wenn sie die Web-Verwaltung nutzt
  Dann ist erkennbar, dass Daten nur im laufenden InMemory-Zustand existieren
  Und Prozessende oder Reset Änderungen verlieren kann

Szenario: Reset ist nur aus einer berechtigten lokalen Sitzung ausführbar
  Angenommen, die Nutzerin ist nicht als Administratorin authentifiziert oder die Anfrage kommt nicht aus dem für die lokale Anwendung erlaubten Vertrauensbereich
  Wenn sie die Reset-Aktion aufruft oder absendet
  Dann wird der Reset abgelehnt
  Und Zustand, Seed-Zugang und aktive andere Sitzungskontexte bleiben unverändert

Szenario: Berechtigte Nutzerin bestätigt Reset ausdrücklich
  Angenommen, eine lokal berechtigte angemeldete Administratorin fordert Reset an
  Wenn sie die verständliche Warnung ausdrücklich bestätigt
  Dann wird der gesamte aktuelle InMemory-Verwaltungszustand verworfen und ein frischer Zustand einschließlich Seed-Systemobjekten und Seed-Administrator hergestellt
  Und frühere Sitzungs-Token werden ungültig
  Und alle vorherigen Browser-Sitzungen verlieren ihre Berechtigung
  Und die Oberfläche bestätigt den tatsächlich erreichten frischen Zustand

Szenario: Abgebrochener Reset verändert nichts
  Angenommen, die Administratorin hat den Reset-Dialog geöffnet
  Wenn sie abbricht oder die Bestätigung nicht gültig abschließt
  Dann bleiben Verwaltungszustand, Seed-Zugang und bestehende Sitzungen unverändert

Szenario: Reset stellt keinen festen Zugang her und macht das neue Passwort einmalig auffindbar
  Angenommen, ein bestätigter Reset hat einen neuen Seed-Administrator erzeugt
  Wenn der sichere lokale Ausgabeweg das neu erzeugte Initialpasswort einmal anzeigt
  Dann ist der Benutzername des Seed-Administrators ebenfalls klar erkennbar
  Und das Passwort muss beim ersten Login geändert werden
  Und das Passwort wird anschließend weder erneut angezeigt noch protokolliert
  Und es gibt kein festes oder allgemein bekanntes Standardpasswort

Szenario: Fehlgeschlagener Reset erzeugt keinen irreführenden Teilerfolg
  Angenommen, beim Reset kann kein vollständiger frischer Zustand hergestellt werden
  Wenn der Vorgang fehlschlägt
  Dann wird kein Erfolg oder neues Initialpasswort ausgegeben
  Und die Nutzerin erhält eine sichere allgemeine Fehlermeldung ohne Geheimnisse oder technische Details

Szenario: Neustart stellt vorherige InMemory-Änderungen nicht wieder her
  Angenommen, die Nutzerin hat Daten geändert
  Wenn die Anwendung beendet und neu gestartet wird
  Dann werden die vorherigen Änderungen nicht wiederhergestellt
  Und der neue Startzugang wird nach denselben sicheren Regeln wie beim erstmaligen Start bereitgestellt
```

**Scope IN:** ehrliche querschnittliche Ergebnisdarstellung; Hinweis auf Flüchtigkeit; explizite Reset-Aktion in der Web-Oberfläche; Berechtigungs- und lokale Vertrauensgrenze; vollständige Invalidierung alter Sitzungen/Token; neuer InMemory-Ausgangszustand inklusive Seed-Admin und sicherer Initialzugangsausgabe.

**Scope OUT:** PostgreSQL, Backup/Restore, Wiederherstellung vorheriger Änderungen, Passwort-Recovery, Reset aus dem statischen Showcase, Produktivbetrieb oder Offenlegung technischer Stacktraces.

**Abhängigkeiten, fachliche Randbedingungen und offene Fragen:** Reset setzt WA-1 und WA-2 voraus. **Fachliche Annahme zur noch nicht explizit festgelegten Reset-UX:** Nur eine aktive lokale Administrator-Sitzung darf den Reset anfordern; vor Ausführung ist eine deutliche, abbrechbare Bestätigung erforderlich. Danach wird der gesamte Bibliothekszustand samt Seed-Zugang neu erzeugt und alle bisherigen Sitzungen werden ungültig. Das neue zufällige Initialpasswort wird unmittelbar nach erfolgreichem Reset einmalig in einem dafür vorgesehenen lokalen Ausgabefluss angezeigt. Ein Prozessneustart ist ebenfalls ein frischer Start, ersetzt aber nicht die ausdrücklich gewünschte Reset-Aktion an der Oberfläche.

**Hinweise für Architektur, Sicherheit und UX:** `@architect` muss die Autorisierung der Reset-Anfrage, lokale Vertrauensgrenze, Ablauf/Fehleratomarität, Assembly-/Session-Erneuerung, InMemory-Tokenwiderruf und Geheimnisausgabe klären. Der Reset ist keine normale `SecurityUseCase`-Mutation; es darf keine nicht vorhandene Bibliotheksoperation dafür behauptet werden. UX warnt vor vollständigem Datenverlust und zeigt keine Zugangsdaten vor der Bestätigung oder erneut nach dem einmaligen Ausgabezeitpunkt.

## Gemeinsame fachliche Abnahme

- Der vollständige Endzustand deckt alle browserrelevanten `SecurityUseCase`-Operationen in WA-2 bis WA-7 ab; ausgenommen sind `revokeUserCliSessions`, `getRolesAsMap` als reine Hilfsform und nicht vorhandene Audit-Abfragen.
- Anonyme Anfragen erhalten keinen geschützten Zugriff. Rechte und Ablehnungen kommen aus der Bibliothek; UI-Zustand und UI-Rollen dürfen diese Prüfung nicht umgehen.
- Anfragen sind über wechselnde und wiederverwendete Arbeitsthreads hinweg sicher voneinander isoliert. Fehlgeschlagene Anfragen hinterlassen keinen nutzbaren Kontext.
- Reset erfordert ausdrückliche Bestätigung und privilegierte lokale Ausführung; er beendet die Gültigkeit aller alten InMemory-Sitzungen und Tokens und erstellt keinen bekannten festen Zugang.
- Es gibt keine dauerhafte Speicherung, keine echten Nutzerdaten und keine Geheimnisoffenlegung. Die Web-Verwaltung bleibt vom statischen React-Showcase getrennt.

## Übergabe

- **An `@architect`:** WA-1 als P0-Sicherheitsgate zuerst technisch zerlegen. Insbesondere die tatsächlichen Fakten berücksichtigen: `SessionTokenPort` existiert aktuell im CLI-Kontext; `SecurityAssembly.sessionTokens()` und `withAuthenticatedSession(token)` arbeiten derzeit über den PostgreSQL-Store und sind nicht als InMemory-Unterstützung anzunehmen. Eine passende InMemory-Tokenfähigkeit sowie sichere per-Anfrage ThreadLocal-Bindung, Fehlerbereinigung, Isolation, Logout und Reset-Lebenszyklus entwerfen, ohne hier eine konkrete HTTP- oder Persistenzarchitektur festzulegen. Danach die übrigen Stories technisch zerlegen.
- **An `@agile-manager`:** In Phasen 0 bis 3 planen; WA-1 blockiert geschützte Funktionen. Die Stories der Phasen 1 und 2 dürfen als kleine unabhängige Lieferungen geplant werden. WA-8 quer zu den Funktionsphasen für Ergebnisdarstellung berücksichtigen, Reset jedoch als eigenen Endzustand ausliefern und abnehmen. Nicht alle Stories zu einem einzigen Release bündeln.

## Annahmen und offene Fragen

- Entschieden: getrennte Web-Verwaltung, keine Umwidmung des vorhandenen Showcase, Verwendung der InMemory-Bibliothek, Reset-Aktion an der Oberfläche und vollständige spätere Abdeckung aller browserrelevanten Use-Case-Fähigkeiten.
- Nicht vorgesehen: CLI-spezifischer Sitzungswiderruf, Audit-Abfrage ohne Use-Case, reine API-Hilfsoperationen ohne Browsernutzen.
- Annahme für den Initialzugang: zufälliges Initialpasswort wird bei erstmaligem Seed und nach Reset einmalig sicher lokal ausgegeben; ein fester Standardzugang ist ausgeschlossen.
- Annahme für Reset: lokal autorisierte angemeldete Administratorin bestätigt ausdrücklich; danach sind Daten und sämtliche bisherigen Sitzungskontexte/Token verworfen. Die genaue lokale Vertrauensgrenze und sichere Berechtigungsprüfung sind Architekturaufgaben.
- **Blockierende technische Klärung:** sichere Zuordnung des Bibliotheks-ThreadLocal-Kontexts zu HTTP-Anfragen sowie passendes InMemory-Tokenverhalten. Ohne geschlossenes WA-1-Gate sind Login und geschützte Web-Stories nicht umsetzungsbereit.
- Es verbleibt keine blockierende Produktentscheidung für die Story-Definition. Die Reset-UX ist wegen verbleibender Alternativen als explizite Annahme markiert, nicht als Rückfrage.
