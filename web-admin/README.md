# Security Web Admin

Eigenstaendige lokale Referenzanwendung mit echtem Java-Use-Case-Verhalten. Sie bleibt getrennt vom `showcase/`; ihr InMemory-Datenbestand gilt nur bis Prozessende oder Reset. Ausschliesslich fiktive lokale Demo-Daten verwenden.

## Voraussetzungen

- JDK 17 oder neuer
- Maven
- Node.js >= 22.12 und npm
- Ein lokales Terminal mit `System.console()` fuer die einmalige Ausgabe des zufaelligen Seed-Admin-Passworts beim Start und nach Reset

## Lokal bauen

Die folgenden PowerShell-Befehle starten aus dem Monorepo-Root. Der Server bezieht `security` als versionierte Maven-Dependency aus GitHub Packages; fuer lokale Arbeit kann die Bibliothek zuerst getestet und ins lokale Maven-Repository installiert werden:

```powershell
Push-Location .\security
mvn test
mvn install
Pop-Location
```

**Wichtig:** Vor `mvn install` (Bibliothek) bzw. `mvn package` (Server) die laufende Demo mit **Ctrl+C** beenden. Unter Windows kann das Ueberschreiben von Jar-Dateien oder Klassen bei laufendem Server dazu fuehren, dass spaeter geladene Klassen fehlschlagen (HTTP 500 bzw. eine allgemeine Fehlermeldung in der Oberflaeche). Danach die Demo neu starten.

Frontend-Abhaengigkeiten reproduzierbar installieren und Assets bauen:

```powershell
Push-Location .\web-admin\frontend
npm ci
npm run typecheck
npm test -- --run
npm run build
Pop-Location
```

Server als eigenstaengigen Consumer bauen und testen:

```powershell
Push-Location .\web-admin\server
mvn clean package
Pop-Location
```

`mvn package` erzeugt nach dem Frontend-Build zusaetzlich `web-admin/server/target/web-admin-demo-<version>.zip`. Das ZIP enthaelt den Server samt eingebettetem Frontend, Runtime-Abhaengigkeiten sowie Startskripte und eine Startanleitung. Fuer die Ausfuehrung des entpackten Demos wird nur Java 17 oder neuer benoetigt; die Startanleitung liegt auch separat unter `README-demo.md`.

Maven-Dependency-Classpath erstellen:

```powershell
Push-Location .\web-admin\server
mvn dependency:build-classpath '-Dmdep.outputFile=target/classpath.txt'
Pop-Location
```

Der Server bindet nur an Loopback (Standardport 8080, optionaler Port als Argument) und verlangt beim Start ein interaktives Terminal. Das zufaellige Initialpasswort wird dort genau einmal ausgegeben. Im Erstlogin erzwingt die Bibliothek den eigenen Passwortwechsel. Ein Reset verwirft den gesamten Zustand, beendet alle Sitzungen und gibt das neue Initialpasswort ausschliesslich im Serverterminal aus.

## Demo starten und beenden

Oeffnen Sie **ein interaktives PowerShell-Terminal** im Ordner `web-admin` und starten Sie beide Dienste mit einem Skript:

```powershell
.\start-demo.ps1
```

Das Skript prueft Voraussetzungen und Ports, startet Vite ohne weiteres Fenster im Hintergrund und den Java-Server im selben Terminal. Die Oberflaeche ist unter `http://127.0.0.1:5175/` erreichbar; die API laeuft auf `http://127.0.0.1:8081/`. Der Server gibt das einmalige Initialpasswort ausschliesslich im PowerShell-Terminal aus. Zum Beenden **Ctrl+C** druecken; das Skript beendet nur die von diesem Lauf gestarteten Prozesse.

Vor dem Start kann die Pruefung ohne Prozesse ausgefuehrt werden:

```powershell
.\start-demo.ps1 -Check
```

Falls einer der Standardports belegt ist, beendet das Skript keinen fremden Prozess. Waehlen Sie stattdessen freie Ports; das Frontend wird automatisch auf den passenden Backend-Port konfiguriert:

```powershell
.\start-demo.ps1 -ServerPort 8082 -FrontendPort 5176
```

Das Frontend-Protokoll wird unter `%TEMP%\security-web-admin-vite.out.log` und `%TEMP%\security-web-admin-vite.err.log` abgelegt.

Der Server bindet ausschliesslich an Loopback. Im Erstlogin erzwingt die Bibliothek den eigenen Passwortwechsel. Ein Reset verwirft den gesamten Zustand, beendet alle Sitzungen und gibt das neue Initialpasswort ausschliesslich im Serverterminal aus. Fuer den gebauten Betrieb liefert der Server die Frontenddateien unter derselben Origin aus.

## GitHub Packages lokal authentifizieren

Der Server bezieht `de.oopexpert.security:security:1.0.0` aus `https://maven.pkg.github.com/oopexpert/oopsecurity`. Fuer den Zugriff benoetigst du einen GitHub-Token mit `read:packages` und die passende Repository-Berechtigung. Stelle den Token in deiner lokalen Umgebung ueber einen geeigneten Credential-Manager als `GITHUB_TOKEN` bereit; schreibe den Wert nicht in Befehle, Projektdateien oder Logs.

In deiner lokalen Maven-Konfiguration (`~/.m2/settings.xml`, niemals ins Repository aufnehmen) muss ein Server mit der ID `github` konfiguriert sein. Verwende deinen GitHub-Benutzernamen als Server-Benutzer und `${env.GITHUB_TOKEN}` als Passwortwert; die Repository-URL ist bereits im Server-POM eingetragen. Zugangsdaten nicht ausgeben, committen oder in Logs kopieren. Die CI stellt den Server-Zugang nur temporaer bereit und verwendet den kurzlebigen `GITHUB_TOKEN`.
