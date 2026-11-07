# Technisches Design: React-Showcase

## Zweck und Entscheidungsrahmen

Dieses Design zerlegt die Stories aus `story-1-showcase.md` und bewahrt die Grenzen aus `strategy.md`. Es beschreibt eine eigenständige, statische React-Anwendung für fiktive Beispiele. Es implementiert weder einen Sicherheitsdienst noch eine Verbindung zur Java-Bibliothek.

## Bestandsaufnahme und verifizierte Tool-Umgebung

- `README.md` beschreibt eine Java-17-Maven-Bibliothek mit CLI; es dokumentiert keine Weboberfläche und keine HTTP-/REST-API. Ihre dokumentierte Funktionsreferenz ist die fachliche Quelle für Showcase-Aussagen; bei Unklarheiten sind README, Java-Implementierung und Tests zusammen zu prüfen.
- `AGENTS.md` schützt Java-/Maven-Regeln, insbesondere: keine Bibliotheks-Runtime-Abhängigkeiten, Java 17, keine unaufgeforderten Maven-POM-/Eclipse-Änderungen und keine Bearbeitung von `target/`.
- Im Repository gibt es am Root eine Maven-`pom.xml`, vorhandene Java-Quell- und Testbäume unter `src/`, GitHub Actions für Maven und derzeit kein Frontend-Verzeichnis, keine `package.json` und kein vorhandenes React-/Frontend-Tooling. `.gitignore` ignoriert gegenwärtig `/target/`, aber weder Frontend-Buildausgabe noch `node_modules/`.
- Die Prüfung von `PATH` ergab **Node.js v24.15.0**, **npm 11.12.1** und `npx`/Corepack. `pnpm`, `yarn` und das globale `vite` sind nicht verfügbar. Damit ist npm nutzbar; eine lokale Vite-Installation wäre erst nach einer ausdrücklich freigegebenen Abhängigkeitsinstallation verfügbar. Es wurden keine Pakete installiert und keine Versionen durch eine Paketinstallation verifiziert.

## Architekturentscheidung

### Platzierung und Abhängigkeitsgrenze

Das Frontend liegt vollständig unter `showcase/`, separat von `src/`, `pom.xml`, `.classpath`, `.project` und `.settings/`. Maven bleibt Build- und Testsystem für das JAR; npm ist ausschließlich Build- und Testsystem für das Frontend. Keine Frontend-Abhängigkeit kommt in die Maven-POM, kein Maven-Plugin führt npm aus und kein Frontend-Build kopiert Dateien nach `src/main/resources` oder `target/`.

Ports and Adapters, `SecurityUseCase`, Commands/Views, `AccessGuard` und `SecurityAssembly` gelten für die Java-Bibliothek und ihre Implementierungen. Für dieses reine Browser-Showcase sind keine neuen Java-Schichten, Ports, Adapter oder Composition-Root-Änderungen erforderlich: Es gibt keinen Bibliotheksaufruf und keine Backend-Grenze zu verdrahten. Die Browser-App ist eine getrennte Präsentationsanwendung mit lokaler UI-Komposition, nicht ein zusätzlicher Adapter der Java-Bibliothek.

### Empfohlenes Tooling

- Node.js mindestens `22.12`; mit Node `24.15.0` und npm `11.12.1` wurde die Umgebung dieses Auftrags geprüft. `engines` in `showcase/package.json` sollte die Mindestversion deklarieren.
- React und React DOM, TypeScript, Vite und das offizielle React-Plugin `@vitejs/plugin-react` als lokale Frontend-Abhängigkeiten. Vite dev/build/preview dienen ausschließlich als Frontend-Tooling und werden nicht als Teil des Maven-Builds aufgerufen.
- Tests mit Vitest, `jsdom`, `@testing-library/react`, `@testing-library/user-event` und `@testing-library/jest-dom`; keine zusätzliche Browser-/E2E-Infrastruktur für Story 1.
- npm als einziger Paketmanager: `showcase/package-lock.json` versionieren und für reproduzierbare Installation `npm ci` verwenden. Keine parallelen Lockfiles, CDN-Skripte oder zur Laufzeit nachgeladenen Pakete.
- Konkrete Pakete in `showcase/package.json`: `react`, `react-dom`, `vite`, `@vitejs/plugin-react`, `typescript`, `vitest`, `jsdom`, `@testing-library/react`, `@testing-library/user-event`, `@testing-library/jest-dom` sowie `@types/react` und `@types/react-dom`. Bei der späteren Implementierung kompatible, zu diesem Zeitpunkt aktuelle Versionen wählen und durch `package-lock.json` festhalten; hier wurden sie nicht installiert oder getestet.

### Anwendungsstruktur (vorgeschlagen)

```text
showcase/
  package.json
  package-lock.json
  index.html
  vite.config.ts
  tsconfig.json
  src/
    main.tsx
    app/
      App.tsx
    components/
      DemoNotice.tsx
      DemoResetButton.tsx
    data/
      demoData.ts
    features/
      groups/
      roles/
      permissions/
      security-rules/
      integrations/
      login-protection/
    styles/
  tests/
```

Dies ist eine Orientierung, kein Auftrag, alle Verzeichnisse vorab anzulegen. Komponenten und Beispieldaten bleiben innerhalb von `showcase/`; Feature-Unterordner werden erst eingeführt, wenn Stories sie benötigen. `DemoNotice` gehört in den gemeinsamen App-Rahmen, nicht in einzelne Screens, damit Navigation oder wechselnde Ansichten den Hinweis nicht versehentlich entfernen.

### Datenfluss und flüchtiger Zustand

- Ein statischer, ausschließlich fiktiver Fixture-Datensatz liegt in `src/data/`. Er erhält keine Daten aus Netzwerk, Bibliotheks-JAR, Umgebungsvariablen oder einem echten Nutzerkonto.
- Simulierte Interaktionen verändern ausschließlich flüchtigen React-UI-Zustand (zum Beispiel über `useState`/`useReducer`). Reset setzt den Ausgangszustand aus dem Fixture zurück; ein Reload startet die Anwendung neu mit demselben definierten Fixture.
- Keine `localStorage`-/`sessionStorage`-/IndexedDB-/Cookie-/Service-Worker-Speicherung, kein Formular für Passwörter oder Token und kein echtes Login. Keine Fetch-/XHR-/WebSocket-/GraphQL-/API-Aufrufe und keine versteckte Telemetrie.
- Falls ein Demo-Ablauf ein Ergebnis anzeigt, müssen Ergebnis und Herleitung als vorbereitete Simulation gekennzeichnet sein. Keine zweite, vermeintlich autoritative Implementierung der Java-Autorisierungs- oder Passwortschutzlogik in TypeScript bauen. Für begrenzte Szenarien lieber explizite Fixtures mit nachvollziehbar vorbereiteten Ergebnissen/Pfaden verwenden, als Bibliotheksverhalten zu simulieren, das die UI fachlich nicht vollständig verifiziert.

## Geplante Ansichten und Story-Abdeckung

| Ansicht / Inhalt | Stories | Technische Leitplanke |
|---|---|---|
| Gemeinsamer Showcase-Rahmen: permanenter Demo-Hinweis, kurzer Offline-/Statisch-Hinweis, Beispielkennzeichnung, Reset | 1 | Hinweis bleibt auch beim Wechsel der Ansicht und in veränderten Zuständen sichtbar. Reset und Reload führen zum selben Ausgangs-Fixture zurück. |
| Benutzer und Gruppen | 2 | Direkte Benutzer-Mitglieder und Gruppen-Mitglieder unterscheiden; mindestens zwei Ebenen verschachtelter Gruppen erkundbar halten, ohne indirekte Mitglieder als direkte auszugeben. |
| Rechte und Rollen | 3 | Rechte und Rollen typisiert unterscheidbar zeigen; direkte Inhalte und verschachtelte Rollen samt nachvollziehbarem Pfad kenntlich machen. |
| Objektbezogene Berechtigungen | 4 | Subjekt, Grant, Recht/Rolle und konkretes Ziel gemeinsam darstellen. Positive, negative und indirekte Ableitung als Fixture-Fälle zeigen; kein Ergebnis auf ein anderes Ziel übertragen. |
| Selbstabsicherung und Admin-Schutz | 5 | Vorgegebene Fälle für fehlende Anmeldung, fehlendes Recht, geschützte Systemobjekte sowie direkten und indirekten Verlust des letzten Administrators erklären; keinen Admin-Workflow ausführen. |
| Integrations-/Audit-Grenzen | 7 | Audit-Persistenz und fehlende Audit-Abfrage in der Use-Case-API trennen; weder SSO noch verteilte Web-Sitzungen behaupten. Illustrative Audit-Einträge bleiben fiktiv und geheimnisfrei. |
| Login-Sperrschutz | 6 | Als nachrangige Ansicht: vorbereitete, passwortfreie Darstellung der konfigurierbaren konto-bezogenen Standardwerte (5 Fehlversuche in gleitenden 15 Minuten, 15 Minuten Sperre), ohne IP-Bezug oder echte Anmeldung. |

Story 1 ist eine Voraussetzung für alle Ansichten. Stories 2–5 und 7 können nach Story 1 weitgehend unabhängig umgesetzt werden; Story 6 bleibt P2. Diese Tabelle ist eine technische Abdeckungsübersicht, keine Änderung der fachlichen Prioritäten oder Abnahmekriterien.

## Build-, Test- und Bedienpfad

Befehle im Verzeichnis `security/showcase/` (PowerShell):

| Zweck | Geplanter npm-Befehl |
|---|---|
| Reproduzierbare Installation | `npm ci` |
| Lokale Entwicklung | `npm run dev -- --host 127.0.0.1` |
| Produktionsbuild | `npm run build` |
| Build lokal ansehen | `npm run preview -- --host 127.0.0.1` |
| Tests einmal ausführen | `npm test -- --run` |
| TypeScript prüfen | `npm run typecheck` |

Die zugehörigen Scripts sind in `showcase/package.json` anzulegen. Der Dev-/Preview-Server stellt statische Dateien lokal per HTTP bereit; das ist kein App-Backend und die React-App ruft dabei keine API auf. Build/Test-Abhängigkeiten werden nicht mit ausgeliefert. Das auszuliefernde Verzeichnis ist `showcase/dist/` und darf nicht manuell als Quelle bearbeitet werden.

Story-1-Tests mit Vitest/Testing Library sollten automatisiert belegen:

1. Der Demo-/Simulationshinweis ist im gemeinsamen Rahmen sichtbar und bleibt nach Navigation sowie Auswahl/Interaktion sichtbar.
2. Der Einstieg benennt die lokale, statische Demonstration; die verfügbaren Ansichten bieten keine echte Anmeldung, Passwort-/Token-Eingabe, produktive Verwaltungsaktion oder Backend-Integration an.
3. Ein Auswahl-/Demo-Zustandswechsel zeigt eine Simulation an, verändert nur den UI-Zustand und lässt den Hinweis bestehen.
4. Reset stellt den Fixture-Ausgangszustand wieder her. Reload-Verhalten wird durch einen frischen Browser-Page-/App-Start mit demselben Fixture belegt; es gibt keinen Persistenzmechanismus.
5. Test-Fixtures enthalten keine Credentials oder Tokens und verwenden als ausdrücklich fiktiv erkennbare Namen.

Erweiterte Story-Tests ergänzen pro Ansicht die Kriterien der zugehörigen Story: direkte/indirekte Gruppenmitgliedschaft, getrennte Rollen-/Rechtepfade, zielgebundene Grants samt positivem/negativem Ergebnis, Schutz des letzten Administrators einschließlich indirektem Pfad, exakte Login-Schutz-Standardwerte und sachlich korrekte Integrations-/Audit-Aussagen. Fachregeln nicht nur über Screenshot-/Text-Snapshots prüfen; Interaktionen und zugängliche Zustände mit Testing Library beobachten.

CI-Einordnung: Der vorhandene `.github/workflows/verify.yml` validiert Maven einschließlich PostgreSQL-Integration und Restore-Rehearsal. Dieses Design ändert den Workflow nicht. Ein separates Frontend-CI-Gate (Node/npm Setup, `npm ci`, TypeScript-Test und Produktionsbuild) ist eine mögliche spätere Entscheidung, aber kein vorausgesetztes Implementierungsgate für Story 1.

## Responsive-, Accessibility- und Sicherheitsgrenzen

- Mobile- und Desktop-Breiten ohne horizontales Seiten-Scrollen für den Hauptinhalt; Gruppierungs-/Hierarchieinformationen müssen auf schmalen Viewports weiterhin verständlich bleiben.
- Semantische HTML-Landmarks und Überschriftenhierarchie, native Buttons/Links/Selects statt nachgebauter interaktiver Controls, vollständige Tastaturbedienbarkeit und sichtbarer Fokus.
- Statusänderungen für assistive Technik angemessen ankündigen (`aria-live` nur dort, wo ein aktualisiertes Ergebnis tatsächlich mitgeteilt werden muss). Informationen nicht nur über Farbe, Icons oder Hover darstellen; Text-/Symbolbeschriftungen und ausreichender Kontrast.
- Bei Animationen Bewegungsreduktion respektieren oder Animation vermeiden. Zugänglichkeit in automatisierten Tests und bei manueller Tastaturbedienung prüfen.
- Nur Fixture-Daten. Keine echten Personen-/Produktivdaten, Passwörter, Token, Secrets oder Credentials abfragen, speichern, loggen oder in Beispielereignisse kopieren.
- Keine App-seitigen Netzwerkzugriffe, Analytik, Remote-Fonts oder extern nachgeladenen Skripte. React-Inhalte über normale Text-/Attributausgabe darstellen; kein `dangerouslySetInnerHTML` für Fixture-Inhalte. Keine unsicheren dynamischen URLs.
- Die Oberfläche und alle veränderbaren Ergebnisse explizit als Simulation bezeichnen. Eine Auswahl ist kein Grant, ein angezeigtes Permit/Deny keine Prüfung durch die Java-Bibliothek, und UI-Schutz kein tatsächlicher Zugriffsschutz.

## Arbeitspakete und Prüfungen

Die Pakete sind klein und technisch trennbar. Nur Paket 1 ist Voraussetzung für die folgenden Arbeiten. Paket 2 stellt den Story-1-Rahmen separat fertig; die nachfolgenden Konzeptansichten benötigen diesen Rahmen. Keine Pakete werden in dieser Designphase implementiert.

| Paket | Umfang / Schicht | Abhängigkeit | Prüfungen / Abnahmesignal | Geeignete Umsetzungsrolle |
|---|---|---|---|---|
| 1. Frontend-Grundgerüst | `showcase/`: Vite + React + TypeScript, npm Scripts und Lockfile, responsive Root-HTML/App, Ignorierregeln für `showcase/node_modules/` und `showcase/dist/`; keine Maven-/Eclipse-Dateien ändern. | Keine | `npm ci`, `npm run typecheck`, `npm test -- --run`, `npm run build`; bestehende Maven-Tests/`pom.xml` bleiben unberührt. | Frontend-Entwicklerrolle |
| 2. Story-1-Sicherheitsrahmen | Gemeinsames App-Layout, permanenter Demo-Hinweis, Offline-/Demo-Kennzeichnung, ein Fixture, lokaler veränderbarer Beispielzustand und Reset; zunächst eine exemplarische Ansicht. | 1 | Story-1-Kriterien 1–5 automatisiert; Tastatur-/Screenreader-Rahmen prüfen; App hat keinen Persistenz- oder API-Zugriff. | Frontend-Entwicklerrolle; Tests gemeinsam mit dem Frontend-Implementierer |
| 3. Benutzer-/Gruppenbeispiele | `features/groups/` und passender Fixture-Bereich in `data/`; direkte und verschachtelte Mitgliedschaften erkundbar machen. | 2 | Story-2-Kriterien inklusive mindestens zwei Verschachtelungsebenen und resetbarer Demo-Änderung. | Frontend-Entwicklerrolle |
| 4. Rechte, Rollen und Ziel-Grants | `features/roles/`, `features/permissions/` und gezielte Fixture-Pfade; Simulation bewusst begrenzt halten. | 2; nachgelagerte Stories 3/4 können bei Bedarf getrennt gemergt werden | Story-3/4-Kriterien, einschließlich getrennter direkter/indirekter Pfade sowie positivem und negativem Zielobjektfall. | Frontend-Entwicklerrolle; fachliche Fakten gegen README/Java-Tests prüfen |
| 5. Sicherheits- und Integrations-Erklärungen | `features/security-rules/` und `features/integrations/`; P1-Regeln aus Stories 5/7 korrekt, nicht ausführbar und geheimnisfrei darstellen. | 2 | Story-5/7-Kriterien, insbesondere letzter Admin bei indirekten Änderungen und die getrennten Aussagen zu Audit-Persistenz/-Abfrage. | Frontend-Entwicklerrolle; fachliche Validierung gegen Java-Dokumentation und Tests |
| 6. Login-Schutz-Szenario | `features/login-protection/`; optionaler, rein passwortfreier P2-Ablauf mit konfigurierbaren Szenario-Fixtures. | 2 | Story-6-Kriterien; 5/15-Minuten-/15-Minuten-Standard korrekt, gleicher generischer Hinweis und kein Passwort-/Token-Feld. | Frontend-Entwicklerrolle |
| 7. Gesamtprüfung | Frontend-Suite, responsives Layout und Accessibility-Rundgang über alle Ansichten; Maven-POM und Java-Grenzen diff-prüfen. | Je nach freigegebenem Scope 2–6 | `npm ci`, `npm run typecheck`, `npm test -- --run`, `npm run build`; `mvn test` gemäß Maven-Projektrichtlinie, sofern Java geändert wurde oder Gesamtintegration verlangt ist; keine `pom.xml`-/Java-Runtime-Abhängigkeitsänderung. | Frontend-Entwicklerrolle; gezielte Review durch Accessibility-/Security-erfahrene Prüferrolle ist empfehlenswert, aber kein separates E2E-/CI-Gate |

### Review- und Risiko-Hinweise

- **Falscher Eindruck echter Sicherheit:** sichtbare, gemeinsame Demo-Kennzeichnung und keine Login-/Admin-Formulare oder Backend-Sprache; Story-1-Tests müssen über Navigation/Interaktionen hinweg greifen.
- **Fachlich falsche Simulation:** Fakten aus der maßgeblichen README und passenden Java-Tests gegenprüfen; Ergebnis-Fixtures mit Herleitung/Ziel kennzeichnen; keinen zweiten Autorisierungs-Engine im Browser bauen.
- **Maven-Verunreinigung:** Frontend ausschließlich in `showcase/` halten; keine npm-Plugin-Ausführung in Maven, keine Änderung der Bibliotheks-Runtime-Dependencies oder Eclipse-Metadaten. Git-Diff kontrolliert betroffene Pfade.
- **Fixture- und Browserdaten:** keine persisten Speicher-APIs; Test auf Ausschluss von Passwort-/Token-Formularen und Netzwerk-APIs. Lokaler statischer Dev-Server ist nicht mit einem Backend gleichzusetzen.
- **Toolchain-Drift:** Node ist vorhanden, aber Frontend-Abhängigkeiten fehlen und wurden nicht installiert. Lockfile und spätere Build-/Testläufe sind Voraussetzung für belastbare Kompatibilitätsaussagen.
- **CI-/Release-Scope:** Der aktuelle Maven-Verify-Workflow deckt npm nicht ab. CI-Ausbau muss ausdrücklich separat entschieden werden; der Vite-Build darf nicht unbeabsichtigt ins Maven-Artefakt oder Release-JAR gelangen.

## Geplante Ergänzungen für `AGENTS.md`

Für spätere Frontend-Arbeiten sollte `AGENTS.md` eine eigene, klar abgegrenzte Sektion „React-Showcase (`showcase/`)“ erhalten. Sie soll Java-Regeln nicht lockern, sondern auf Folgendes begrenzen:

1. **Verzeichnisgrenze/Quellen:** React-/TypeScript-/CSS-/HTML-Quellen und npm-Manifeste ausschließlich in `showcase/`; Java-Bibliotheksverhalten aus `README.md` und passenden Java-Tests ableiten. Kein npm-Inhalt in Maven-JAR, `src/`, POM oder Eclipse-Projektdateien.
2. **Runtime und Paketmanager:** Node.js `>=22.12`, npm als einziger Paketmanager, `showcase/package-lock.json` als Lockfile; Installation und alle Frontend-Befehle aus `showcase/` mit `npm ci` bzw. den obigen `npm run`-Scripts. Dependencies lokal deklarieren, keine CDN-/Remote-Runtime-Imports.
3. **Prüfpfad:** mindestens `npm run typecheck`, `npm test -- --run` und `npm run build`; Maven-Befehle bleiben separat und werden weiterhin nach dem bestehenden Java-Workflow ausgeführt. Vorhandenes `.github/workflows/verify.yml` nicht als Frontend-CI darstellen, solange es nicht geändert wurde.
4. **Demo-only und Datenschutz:** ausschließlich vorgegebene fiktive Daten, flüchtiger UI-Zustand, Reset und Reset bei Reload; keine HTTP/API-/WebSocket-Verbindung, Authentifizierung, produktive Verwaltung, echten Credentials/PII/Tokens, Telemetrie oder Speicherung in Browser-Persistenz.
5. **UI-Qualität/Sicherheit:** responsives und tastaturbedienbares semantisches React-UI; sichtbarer Demo-Hinweis in jeder Ansicht/Zustandslage; keine Darstellung simulierter Ergebnisse als echte Java-Prüfung; Ausgabe über sichere React-Textbindung.
6. **Buildausgaben:** `showcase/node_modules/` und `showcase/dist/` nicht manuell bearbeiten und ignorieren; npm-Manifeste/Lockfile sind die verwaltete Ausnahme zur bestehenden Java-Dependency-Regel. Diese Klarstellung darf die harte Vorgabe „keine Java-Runtime-Dependencies“ nicht aufweichen.

Diese Ergänzung ist in diesem Auftrag **nicht** in `AGENTS.md` umgesetzt; Änderungen daran gehören in ein gesondertes, explizit freigegebenes Implementierungspaket.

## opencode-Neustart und Agent-Regeln

Repo-`AGENTS.md` und lokale `.opencode/`-Konfiguration sind unterschiedliche Quellen: `AGENTS.md` enthält projektbezogene Arbeitsregeln, während `.opencode/` gemäß Projektregeln lokale Agent-Konfiguration und ignoriert ist. Aus den hier geprüften Projektdateien lässt sich nicht belegen, ob opencode Änderungen an `AGENTS.md` in einer laufenden Sitzung automatisch neu lädt. Daher wird kein dynamisches Reload-Verhalten behauptet.

Für die Erstellung dieses Designs ist kein Neustart erforderlich. Falls `AGENTS.md` später geändert wird und eine Agent-Sitzung die geänderten Regeln sicher neu einlesen muss, die Datei explizit erneut lesen und eine neue Sitzung bzw. einen opencode-Neustart verwenden, wenn das verwendete Laufzeitverhalten nicht anderweitig verifiziert ist. Die lokale `.opencode/`-Konfiguration muss dafür nicht automatisch geändert werden.

## Status dieser Vorlage

Design und Arbeitspakete, keine Implementierungsfreigabe. Es wurden keine Pakete installiert, kein React-Code geschrieben, `AGENTS.md`, Maven-POM und CI wurden nicht geändert. Die Abhängigkeiten und npm-Befehle sind Planungsentscheidungen; erst die Umsetzung und ihre Testläufe können ihre Kompatibilität tatsächlich bestätigen.
