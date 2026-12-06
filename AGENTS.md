# AGENTS.md (Monorepo-Workspace)

## Struktur und Git-Uebergang
- Monorepo-Struktur: `security/` Java-17-Bibliothek, `showcase/` statisches React-Showcase, `web-admin/` lokale Web-Verwaltungsdemo, `.github/workflows/` Root-CI.
- Das Git-Root liegt im Monorepo-Root; alle Git-Befehle dort ausfuehren. Historie, Remote und bestehende Tags bleiben im selben Repository erhalten.
- `security/AGENTS.md` ist die fachliche Quelle fuer Java/Maven-Regeln. CI fuer das Ziel-Monorepo liegt im Root `.github/workflows/`; GitHub Actions verwenden als Arbeitsverzeichnisse `security/`, `web-admin/server/`, `web-admin/frontend/` oder `showcase/`.
- `showcase/` und `web-admin/` sind eigene Anwendungen und duerfen im jeweiligen Scope geaendert werden. Keine Bibliotheks- oder Web-Admin-Konfigurationsaenderungen ohne expliziten Auftrag.

## Allgemeine Regeln
- Bibliotheks-Build und -Tests laufen in `security/`; Web-Anwendungen haben eigene Arbeits- und Buildverzeichnisse.
- Die fruehere Einschraenkung, ausschliesslich `security/` zu bearbeiten, stammte aus einer inzwischen entfallenen Referenzimplementierung. Erlaubte Anwendungen sind `showcase/` und `web-admin/`; die Java-Bibliothek bleibt ausschliesslich in `security/`.
- Buildausgaben (`security/target/`, `web-admin/server/target/`, `showcase/dist/`, `web-admin/frontend/dist/`, `node_modules/`) nicht manuell bearbeiten.
- Sprache: Doku und Benutzertexte Deutsch, Code-Bezeichner Englisch, ohne Umlaute in Code und in `AGENTS.md` (ae/oe/ue/ss).
- Fuer alle neuen oder geaenderten Web-Oberflaechen, Formulare und UI-relevanten Stories gelten die verbindlichen Standards aus `.opencode/skills/ui-ux-interaction-standards/SKILL.md`. Stories enthalten pruefbare UX-Kriterien; Implementierungen verwenden fachlich lesbare Bezeichnungen, passende semantische Bedienelemente, barrierearme Rueckmeldungen und eine aufgabenorientierte Informationsstruktur. Technische IDs duerfen nicht als Formularwerte oder Auswahloptionen offengelegt werden.
- Shell ist Windows PowerShell 5.1: kein `&&` (stattdessen `cmd1; if ($?) { cmd2 }`), Pfade mit `\`, Classpaths mit `;` immer in Anfuehrungszeichen setzen. Mehrzeilige Textaenderungen mit dem edit-/write-Tool statt per PowerShell-`.Replace`-Skript (scheitert still an Zeilenenden); keine Hilfsfunktionen mit Alias-Namen (`R` = Invoke-History) und keine Brace-Pfade (`{A,B}`) in Pfadargumenten. `git fetch`/`git push` schreiben Fortschritt nach stderr: mit `2>&1` meldet PowerShell 5.1 `NativeCommandError` trotz Erfolg, Ergebnis per Ausgabezeile oder `$LASTEXITCODE` pruefen.
- Keine Commits, Pushes, Releases oder Loeschungen ohne ausdrueckliche Anweisung.
- `~\.m2\settings.xml` enthaelt Zugangsdaten: nie lesen oder ausgeben; fuer Repository-Pruefungen nur `~\.m2\repository` auflisten.

## Monorepo-CI
- Workflows liegen unter `.github/workflows/` und muessen Aenderungspfade pro Komponente und manuelle `ref`-Auswahl unterstuetzen.
- Node-Installationen in `showcase/` und `web-admin/frontend/` reproduzieren mit `npm ci`; zuerst Frontend-Build, danach Maven-Tests fuer den Web-Admin-Server, weil dessen Ressourcen aus `frontend/dist` kommen.
- Der Web-Admin bezieht `de.oopexpert.security:security:1.0.0` aus GitHub Packages. Security-Releases publizieren das Maven-Artefakt dorthin. Paketauthentifizierung erfolgt nur ueber kurzfristige GitHub-Actions-Tokens bzw. lokal konfigurierte Maven-Credentials; keine Credentials in Dateien, Logs oder Commits.
- Bibliotheksversionen, auf die der Web-Admin zeigt, werden ausschliesslich per separatem, manuellem Version-Pin-PR in `web-admin/server/pom.xml` aktualisiert.
- PostgreSQL-Integrations- und Restore-Tests duerfen nur mit der getrennten Compose-Instanz aus `security/docker-compose.postgres-test.yml` betrieben werden. CI darf Dienste nicht ungefragt starten; ohne ausdrueckliche Freigabe bleiben diese Gates aus.
- `release-please-config.json` und `.release-please-manifest.json` liegen im Monorepo-Root. Komponenten-Tags verwenden Praefixe (`security-v...`, `web-admin-v...`). Die Startversion des Web-Admin-Servers ist `0.1.0`; ein Release-ZIP wird aus `web-admin/server` mit dem Frontend-Build gepackt.
- Den bestehenden Tag und das Release `v1.0.0` weder umbenennen noch loeschen; `security-v1.0.0` bleibt Alias auf denselben Commit.
- Der einmalige Workflow `Publish Existing Security Package` wurde mit `v1.0.0` ausgefuehrt; nicht erneut ohne ausdrueckliche Freigabe starten.
- Der temporaere `bootstrap-sha` im Release-Please-Config ist der bisherige `main`-Commit vor der neuen Feature-/Strukturarbeit; erst entfernen, wenn jede Komponente ohne eigenen Release-Tag (aktuell `web-admin`) ihren ersten Release hat, da er deren Commit-Auswertung begrenzt. `security` ist mit `security-v1.1.0` abgeloest.
- Release-Please-Releases sind Drafts: `gh api repos/.../releases/tags/<tag>` liefert Drafts nicht (HTTP 404). Veroeffentlichen mit `gh release edit <tag> --draft=false [--latest|--latest=false]`.
- Release-Please erstellt Komponenten-Releases mit `GITHUB_TOKEN`; die Releaspipelines werden deshalb direkt als Folgejobs ausgefuehrt und verlassen sich nicht auf durch den Token ausgeloeste Tag-Push-Workflows.
- `.workflow/` ist lokal ignoriert; versionierte Workflow-Dokumente liegen in `security/docs/workflow/`.
