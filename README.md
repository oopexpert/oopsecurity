# Security-Monorepo

Dieses Repository vereint drei getrennte Komponenten:

- `security/`: Java-17-Bibliothek fuer Benutzer-, Gruppen-, Rollen- und Rechteverwaltung. Maven-Details und fachliche Regeln stehen in `security/AGENTS.md`.
- `web-admin/`: lokale Referenzanwendung mit Java-Server und React-Oberflaeche.
- `showcase/`: statisches React-Showcase mit fiktiven Daten.

Die Web-Anwendungen sind keine Laufzeitbestandteile der Java-Bibliothek. Die Web-Admin-Demo arbeitet lokal, nur auf Loopback und mit fluechtigen InMemory-Daten. CI startet keine Dienste und fuehrt keine PostgreSQL-Integrations- oder Restore-Tests aus. Diese Tests duerfen lokal nur mit der getrennten Compose-Testinstanz ausgefuehrt werden.

## Voraussetzungen

- JDK 17 oder neuer und Maven
- Node.js >= 22.12 und npm fuer beide Frontends
- Fuer den Web-Admin-Build mit leerem lokalem Maven-Cache: Leseberechtigung fuer `de.oopexpert.security:security:1.0.0` aus GitHub Packages (lokal kann alternativ vorher `security/` mit `mvn install` gebaut werden)

## Java-Bibliothek bauen

Im Workspace-Root ausfuehren:

```powershell
Push-Location .\security
mvn test
mvn install
Pop-Location
```

`mvn install` stellt das Bibliotheksartefakt im lokalen Maven-Repository bereit. Die projektspezifischen Maven-Vorgaben stehen in `security/AGENTS.md`.

## Web-Admin bauen

Zuerst Frontend-Abhaengigkeiten reproduzierbar installieren und Assets bauen; anschliessend den Server testen und paketieren:

```powershell
Push-Location .\web-admin\frontend
npm ci
npm run typecheck
npm test -- --run
npm run build
Pop-Location

Push-Location .\web-admin\server
mvn clean package
Pop-Location
```

Der Server verwendet `security:1.0.0` aus GitHub Packages. Lokal muss Maven dafuer mit einem kurzlebigen bzw. persoenlich verwalteten Token mit `read:packages` konfiguriert sein. Token niemals in dieses Repository, in Befehlszeilen oder Logs schreiben. Bibliotheks-Dependency-Versionen werden per separatem, manuellem Version-Pin-PR in `web-admin/server/pom.xml` aktualisiert. Hinweise zur lokalen Maven-Konfiguration und Demo stehen in `web-admin/README.md`.

## Showcase bauen

```powershell
Push-Location .\showcase
npm ci
npm run typecheck
npm test -- --run
npm run build
Pop-Location
```

## CI und Releases

Die Workflows liegen in `.github/workflows/` und sind fuer die zukuenftige Monorepo-Root-Struktur vorgesehen. Komponentenpruefungen reagieren auf ihre jeweiligen Aenderungspfade; fuer manuelle Laeufe auf Release-PRs die Release-Branch explizit als `ref` angeben. CI startet keine Dienste und fuehrt keine PostgreSQL-Tests aus.

Security- und Web-Admin-Releases werden durch Release Please vorbereitet. Security-Releases publizieren das Maven-Artefakt in GitHub Packages und haengen das JAR an das passende GitHub Release an. Web-Admin-Releases enthalten ein reproduzierbares ZIP mit Server-JAR, Runtime-Abhaengigkeiten, Frontend und Startskripten. Die Komponenten erhalten getrennte Tags `security-vX.Y.Z` und `web-admin-vX.Y.Z`; nur Security-Releases werden als Latest markiert. Nach dem Strukturcommit und ausdruecklicher Freigabe kann `security-v1.0.0` als Alias auf den bisherigen `v1.0.0`-Commit gesetzt und der Workflow **Publish Existing Security Package** manuell gestartet werden; der vorhandene Tag und Release werden dabei nicht veraendert.

## Struktur-Uebergang

Das aktuelle Git-Root ist bis zu einem separat abgestimmten Strukturcommit weiterhin `security/`. Diese Root-Dateien sind fuer das Ziel-Monorepo vorbereitet; `.git` wird nicht verschoben. Java-Bibliotheksdateien unter `security/` sind unabhaengig von dieser Root-Dokumentation zu behandeln. Vor dem Strukturcommit muessen die Root-Dateien zusammen mit `security/`, `web-admin/` und `showcase/` gestaged werden; offene Aenderungen in `security/` muessen dabei erhalten bleiben.
