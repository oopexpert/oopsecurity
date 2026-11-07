# AGENTS.md (Monorepo-Workspace)

## Struktur und Git-Uebergang
- Zielstruktur des abgestimmten Monorepos: `security/` Java-17-Bibliothek, `showcase/` statisches React-Showcase, `web-admin/` lokale Web-Verwaltungsdemo, `.github/workflows/` Root-CI.
- Bis zum separat abgestimmten Strukturcommit bleibt das tatsaechliche Git-Root `security/`. Der Workspace-Root ist derzeit noch kein Git-Repository. Root-Dateien und CI sind fuer die Zielstruktur vorbereitet; keine `.git`-Verschiebung und keine Git-Operationen zum Umbau.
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
- `release-please-config.json` und `.release-please-manifest.json` gehoeren nach dem Strukturcommit in den Monorepo-Root. Komponenten-Tags verwenden Praefixe (`security-v...`, `web-admin-v...`). Die Startversion des Web-Admin-Servers ist `0.1.0`; ein Release-ZIP wird aus `web-admin/server` mit dem Frontend-Build gepackt.
- Vor der ersten Release-Please-Ausfuehrung nach der Migration muss der bestehende Security-Release `v1.0.0` als Komponenten-Tag `security-v1.0.0` auf demselben Commit verfuegbar sein. Den Alias erst nach Strukturcommit und ausdruecklicher Freigabe erstellen; die bestehenden Tags/Releases weder umbenennen noch loeschen.
- Das bestehende Security-Release `v1.0.0` wurde nicht zu GitHub Packages publiziert. Den einmaligen Workflow `Publish Existing Security Package` erst nach Strukturcommit und ausdruecklicher Freigabe mit `v1.0.0` starten; er beschraenkt sich auf genau dieses Artefakt.
- Der temporaere `bootstrap-sha` im Release-Please-Config ist der bisherige `main`-Commit vor der Strukturmigration; nach der ersten erfolgreich gemergten Release-PR entfernen.
- Release-Please erstellt Komponenten-Releases mit `GITHUB_TOKEN`; die Releaspipelines werden deshalb direkt als Folgejobs ausgefuehrt und verlassen sich nicht auf durch den Token ausgeloeste Tag-Push-Workflows.
