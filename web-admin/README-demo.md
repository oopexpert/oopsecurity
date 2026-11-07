# Security Web Admin – Demo

Benötigt wird Java 17 oder neuer. Entpacken Sie das ZIP und starten Sie die Anwendung aus einem interaktiven Terminal im entpackten Ordner:

- Windows PowerShell: `./start-demo.ps1` (optional: `./start-demo.ps1 -Port 8082`)
- Linux/macOS: `./start-demo.sh` (optional: `./start-demo.sh 8082`)

Öffnen Sie danach <http://127.0.0.1:8080/> (bei anderem Port entsprechend angepasst). Das Serverprogramm läuft im Vordergrund; beenden Sie es mit Ctrl+C. Ein interaktives Terminal ist erforderlich, da das zufällige Initialpasswort ausschließlich dort einmalig angezeigt wird. Verwenden Sie nur fiktive Demo-Daten.

Die Anwendung bindet ausschließlich an Loopback. Ihr Datenbestand ist flüchtig und geht beim Beenden verloren. Zugangsdaten oder Umgebungsvariablen müssen zum Start nicht gesetzt werden.
