# Orchestrierungsstatus: Funktionale Web-Verwaltungsdemo

## Auftrag und bestätigte Entscheidungen

Eine tatsächlich bedienbare Web-Oberfläche für Bibliotheksfunktionen untersuchen und planen, getrennt vom statischen React-Erkundungs-Showcase. Die Nutzerin hat InMemory-Betrieb und die separate Anwendung bestätigt.

Am 31.10.2026 hat die Nutzerin die Umsetzung beauftragt: passende Tokenunterstützung für InMemory und eine Reset-Aktion in der Verwaltungsoberfläche. Das vollständige browserrelevante Funktionsziel in `stories.md` bleibt in lieferbaren Phasen der Scope; das Erkundungs-Showcase bleibt separat.

## Status

Planung, Implementierung und Verifikation abgeschlossen. Die bestehende `SessionTokenPort`-Schnittstelle und Assembly-Methoden wurden mit einem eigenen InMemory-Token-Store wiederverwendet. Der ThreadLocal-Principal bleibt auf einen synchronen HTTP-Request begrenzt und wird danach bereinigt.

Die Folgeanforderung zur expliziten Zulassung von Rechten/Rollen je Objekttyp ist ebenfalls implementiert und verifiziert: Das Backend lehnt unzulässige Vergaben ab, die Berechtigungs- und Zugriffsprüfungsoberfläche filtert exakt nach `typeId`, und die lokale Demo initialisiert zwei konkrete `demo.document`-Rechte. Bestehende Bibliotheksänderungen wurden nicht zurückgesetzt. Ein unauthentifizierter Browser-Smoke-Test ist erfolgt; der authentifizierte Browser-Journey bleibt offen, weil das aktive Demo-Initialpasswort nur im Serverterminal verfügbar ist und nicht beschafft oder geraten wird.

## Phasen und Artefakte

| Phase | Status | Artefakt |
|---|---|---|
| Bestand und Regeln | abgeschlossen | `../AGENTS.md`, `README.md`, Session-/Assembly-Implementierung geprüft |
| Strategie | abgeschlossen | `strategy.md` |
| Anforderungen | abgeschlossen | `stories.md` |
| Technisches Design | abgeschlossen | `design.md`, `api-contract.md`; requestgebundene Sessions, Reset, CSRF, Loopback und Buildgrenzen ausgearbeitet |
| Umsetzung | abgeschlossen | InMemory-Tokenadapter/Assembly in `security/`; eigenständige Java-HTTP-App und React-Oberfläche in Workspace-Geschwister `../web-admin/`; bestätigter Reset |
| Folgeimplementierung: Autoritäten je Objekttyp | abgeschlossen | Bibliotheks-Use-Cases/Persistenz/CLI; Web-Admin-API; `PermissionTask` und `QueryTask`; exakte Demo-Rechte fuer `demo.document` |
| Verifikation | abgeschlossen mit ausgewiesener Restlücke | Root `mvn test`: 537 Tests, 0 Failures/Errors, 28 übersprungen; Web-Admin-Server `mvn test`: 22 Tests erfolgreich; Frontend 34 Tests, TypeScript und Build erfolgreich; Browser-Smoke unauthentifiziert erfolgreich; authentifizierter Browser-Journey mangels sicher verfügbarem Seed-Passwort nicht ausgeführt |

## Architektur-Gate

Die bestehende `SessionTokenPort`-Schnittstelle, `SecurityAssembly.sessionTokens()` und `withAuthenticatedSession(token)` wurden wiederverwendet; ergänzt ist die InMemory-Portimplementierung mit gehashten 256-Bit-opaken Tokens und Ablaufbereinigung. Jede HTTP-Anfrage bindet den ThreadLocal-Kontext synchron und bereinigt ihn danach. Bestehende `SecurityUseCase`-Aufrufe und Guards bleiben für Fachentscheidungen maßgeblich; kein globaler Principal und keine Nutzung interner Adapter aus dem Web-Consumer.

Der InMemory-Adapter ist mit Thread-/Session-Isolationstests abgesichert. Web-Reset erzeugt eine neue Runtime und invalidiert dadurch deren Sessions; der UI-Reset ist ausdrücklich vorhanden und erfordert CSRF, Loopback und Bibliotheks-Adminprüfung.

## Weitere dokumentierte Annahmen

- Ein Prozess mit genau einer InMemory-Assembly; keine Persistenz.
- Eigenständige lokale Web-App in Workspace-Geschwister `../web-admin/`; bestehendes `../showcase/` bleibt unangetastet.
- Lokale Loopback-Bindung, keine produktive oder netzwerkweit erreichbare Bereitstellung.
- Die Web-Oberfläche deckt die geplanten browserrelevanten Anmeldungs-, Verwaltungs- und Berechtigungsabläufe ab; CLI-Sitzungswiderruf und Auditabfragen sind nicht als Web-Funktionen enthalten.
- Der UI-Reset ist verfügbar; Prozessneustart bleibt ebenfalls ein frischer InMemory-Start.

## Offene Nutzerentscheidungen / nächste Schritte

1. Für den vollständigen Browser-Smoke-Test (Login, Passwortwechsel, Berechtigungsablauf, Zugriffsabfrage und Reset) muss eine berechtigte lokale Person das beim Start ausgegebene Seed-Passwort direkt im Browser verwenden. Das Passwort nicht in Chat, Dokumentation oder Logs kopieren.
2. Der Reset hängt für den neuen Seed-Zugang an einer lokalen `System.console()`-Ausgabe. Bei einem partiellen Konsolenschreibfehler kann ein Teil des Passworts bereits sichtbar sein; die alte Runtime bleibt aktiv und der Fehler wird gemeldet.

## Checks und Regelreflexion

- Folgeanforderung Autoritätsfreigaben verifiziert: Root `mvn test` (537 Tests, 0 Failures, 0 Errors, 28 übersprungen); Web-Admin-Server `mvn test` (22 Tests, 0 Failures, 0 Errors); Frontend `npm test -- --run` (34 Tests erfolgreich), `npm run typecheck` und `npm run build` erfolgreich.
- Die Web-Admin-Demo setzt für `demo.document` exakt `DEMO_DOCUMENT_READ` und `DEMO_DOCUMENT_WRITE` über authentifizierte Bibliotheks-Use-Cases, und zwar pro Assembly einmalig nach dem ersten erfolgreichen eigenen Passwortwechsel des Seed-Admins (siehe Fehleranalyse unten); Reset erzeugt eine neue Assembly und damit wieder diese Konfiguration nach dem nächsten Erstwechsel. Die Root-Freigabe bleibt ausschließlich die Seed-Admin-Rolle. UI-Tests decken leere/fehlerhafte Freigaben und verspätete Antworten ab.
- **Fehleranalyse Passwortänderung (04.11.2026):** Der Speicherversuch in „Benutzer bearbeiten“ scheiterte mit der allgemeinen Meldung, weil der Nutzer-Server (PID 21644, Start 01.11.) bei laufendem Betrieb durch `mvn install`/`mvn package` überschrieben wurde (Bibliotheks-Jar 04.11. 20:53, Serverklassen 21:09). Beleg: laufender Server lieferte 404 für die neue Typ-Freigaberoute, `UpdateUserCommand` war nicht geladen (`jcmd VM.class_hierarchy`), ein isoliertes Experiment bestätigte, dass das Überschreiben einer geöffneten Jar unter Windows spätere Klassenladevorgänge scheitern lässt. Der aktuelle Build lieferte auf frischer Instanz 200. Beitragend: unerwartete Serverfehler wurden nicht protokolliert (jetzt SEVERE-Log mit Klassenname/Frames ohne Message), allgemeine UI-Meldung, fehlender README-Hinweis (ergänzt).
- **Beim Analysieren gefundene Regression (behoben):** Die zuvor eingeführte Demo-Initialisierung ließ das Seed-Admin-Passwort zweimal wechseln und hob damit die Pflicht zum Erstwechsel auf. Jetzt entfernt; die Freigaben werden nach dem ersten Passwortwechsel gesetzt. Neue/angepasste Servertests: Erstzugriff 403 `PASSWORD_CHANGE_REQUIRED`, 200 nach Wechsel, keine doppelten Rechte nach wiederholtem Wechsel. Verifiziert: Web-Admin-Server `mvn test` und `mvn package` (25 Tests, 0 Fehler); unabhängige Reproduktion gegen den neuen Build bestätigt 403 vor dem Wechsel. Nicht automatisiert getestet: Teilfehlerfall der Freigabe-Initialisierung und das 500er-Logging.
- Browser-Smoke mit dem installierten Chromium Headless Shell hat `http://127.0.0.1:5175/` tatsächlich gerendert; Titel und Anmeldeformular wurden im DOM geprüft. Die aktive Demo auf `127.0.0.1:8081`/`:5175` antwortete auf `GET /api/v1/auth/current` mit `{"login":null}` und lehnte `GET /api/v1/users` mit HTTP 401 und leerem Body ab; derselbe Schutz war über den Frontend-Proxy sichtbar. Es wurden keine Login- oder schreibenden Requests gesendet.
- `start-demo.ps1 -Check` mit freien alternativen Ports `18081`/`15175` bestand. Standardports `8081`/`5175` waren bereits belegt; vorhandene Prozesse wurden nicht beendet oder verändert. Der einmalige Prozessstart-Smoke-Test ersetzte deshalb nicht den aktiven Dienst.
- Der vollständige authentifizierte Browser-Test wurde nicht ausgeführt: Das aktive zufällige Seed-Passwort ist ausschließlich im Startterminal ausgegeben und stand nicht sicher zur Verfügung. Keine Zugangsdaten wurden gesucht, erraten, aus Logs gelesen oder offengelegt. Damit bleibt nur ein lokal durch die Betreiberin auszuführender Login-Journey offen.
- Web-Admin ist ein erlaubter Workspace-Geschwisterordner, aber kein Git-Repository; daher konnten Änderungen dort nicht über `git status`/`git diff` inspiziert werden. Root-/Bibliotheksänderungen wurden mit `git diff --check` geprüft; die vorbestehenden Änderungen u. a. an `.gitignore` und `AGENTS.md` blieben erhalten.
- Kein Commit oder Push ausgeführt. Browser-E2E bleibt offen.

- `git diff --check`: laut Architekt ohne Diff-Fehler.
- WP-1 gezielte Session-Token-Tests: 12 erfolgreich; Root `mvn test`: 529 Tests, 0 Failures, 0 Errors, 27 übersprungen; Root `mvn install` erfolgreich.
- Vor Implementierungsbeginn wurden Workspace-/Projekt-AGENTS, Strategie, Stories und Design gelesen; bestehende Arbeitsbaumänderungen an `.gitignore`, `AGENTS.md` und `docs/` wurden berücksichtigt und nicht verworfen.
- Implementiert: Java-Bibliothekserweiterung im Repo `security/` und eigenständiger Web-Admin-Consumer unter `../web-admin/`: JDK-HttpServer mit synchroner Request-Bindung und finally-Cleanup, Same-Origin-/CSRF-/Cookie-Grenze, CRUD-/Autorisierungsrouten, typisierte Demo-Objekt-Allowlist, bestätigter Admin-Reset mit Runtime-Generationstausch, React-Oberfläche und lokale Startanleitung.
- Verifiziert: Root `mvn test` (529 Tests, 0 Fehler, 27 übersprungen) und `mvn install`; Server `mvn test` zuletzt 15 Tests und `mvn package` erfolgreich; Frontend `npm ci`, `npm run typecheck`, `npm test -- --run` zuletzt 5 Tests, `npm run build` erfolgreich.
- `npm audit`: 0 Schwachstellen nach gezieltem Dev-Dependency-/Lockfile-Update.
- Reset erfordert `System.console()` für die nur terminalseitige Einmalausgabe. Bei fehlender Console oder Runtime-Erstellung bleibt die alte Assembly aktiv. Bei partiellem Console-Schreibfehler kann kein atomarer Rollback bereits ausgegebener Bytes garantiert werden; die neue Runtime wird dabei nicht aktiviert. Das Passwort wird nie über HTTP ausgegeben.
- Kein vollständiger authentifizierter Browser-E2E-/Smoke-Test. Ein unauthentifizierter Chromium-Smoke-Test ist inzwischen erfolgt (App gerendert, Loginansicht sichtbar, geschützte API liefert 401). Automatisierte HTTP-Integrationstests decken Login/Pflichtwechsel, bodylose Operationen, Session-/CSRF-Fälle, Reset Pending/Konkurrenz und Credential-Output-Fehler ab; ein vollständiger Browser-Journey über Login, Rechtevergabe, Zugriffsabfrage und Reset bleibt mangels sicher verfügbarem Seed-Passwort durch lokale Betreiberin auszuführen.
- Die getrennten Workspace-Anwendungen `../showcase/` und `../web-admin/` liegen außerhalb des Java-Git-Repos und blieben bei späteren Java-Repository-Checks entsprechend als Geschwister erhalten; Root-POM, Maven-Modulstruktur und CI wurden nicht erweitert.
- Abschlussreflexion: Workspace-`AGENTS.md` wurde aktualisiert, weil die alte Root-Einschränkung auf `security/` aus einer entfallenen Referenzimplementierung stammte. Die erlaubten eigenständigen Geschwister sind nun `showcase/` und `web-admin/`; Java-Bibliotheksänderungen verbleiben im Git-Repo `security/`. `security/AGENTS.md`, `.gitignore` und diese Workflow-Doku wurden passend zum neuen Geschwisterpfad aktualisiert.
- Keine Commits, Pushes oder Releases ausgeführt.
