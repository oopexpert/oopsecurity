# Strategiebrief: React-Showcase für `security`

## Kontext und Problem

`security` ist eine einbettbare Java-17-Bibliothek für Benutzer-, Gruppen-, Rollen- und objektbezogene Rechteverwaltung. Im Bestand gibt es eine CLI und Java-Beispiele, jedoch weder ein Frontend noch eine HTTP-/REST-API. Eine Weboberfläche soll die Fachkonzepte anschaulich vermitteln, ohne einen nicht vorhandenen Live-Service vorzutäuschen.

## Nutzer und Nutzenhypothese

Entwicklerinnen und Entwickler, die die Bibliothek evaluieren oder integrieren möchten, können mit einem interaktiven Showcase Konzepte und Beispielabläufe leichter nachvollziehen als allein über Referenzdokumentation oder CLI-Ausgaben.

## Domänengrenzen

Die Java-Bibliothek bleibt verantwortlich für Sicherheitsregeln und Autorisierungsentscheidungen. Die React-Oberfläche ist ein Lern- und Demonstrationsmittel, kein Sicherheitsdienst und keine Verwaltungsoberfläche. Ohne Backend darf sie keine echte Verbindung zur Bibliothek oder produktive Datenverwaltung suggerieren.

## Umfang

**Enthalten:** Bibliotheksfähigkeiten und Grenzen verständlich darstellen; ausgewählte Abläufe mit klar als Demo gekennzeichneten Beispieldaten zeigen; erklären, welche Teile eine einbettende Anwendung bereitstellen muss.

**Nicht enthalten:** Echte Administration, produktive Anmeldungen/Sitzungen, persistente Änderungen, reale Autorisierungsentscheidungen, eine erfundene HTTP-/REST-Anbindung oder Ersatz für CLI und Dokumentation.

## Qualitätsziele und Einschränkungen

- Simulierter Charakter ist dauerhaft und unmittelbar erkennbar.
- Inhalte entsprechen der dokumentierten Bibliothekssemantik; insbesondere sind Gruppen-/Rollenhierarchien, objektbezogene Berechtigungen und Schutzregeln nicht irreführend vereinfacht.
- Keine realen Zugangsdaten oder sensiblen personenbezogenen Daten.
- Verständliche, zugängliche und responsive Oberfläche.
- Das bestehende Maven-JAR und dessen Laufzeitabhängigkeiten bleiben unbeeinflusst, sofern keine gesonderte Integrationsentscheidung fällt.

## Erfolgssignale

Nutzende können zentrale Fähigkeiten und Grenzen der Bibliothek an der Oberfläche nachvollziehen; simulierte Abläufe sind erkennbar von echter Verwaltung getrennt; die Oberfläche behauptet keine Backend-Verbindung.

## Risiken, Annahmen und offene Entscheidungen

- Annahme: Zweck ist Evaluation und Vermittlung, nicht operative Administration.
- Risiko: Eine überzeugende UI kann als echte Sicherheitsverwaltung missverstanden werden; Kennzeichnung und Demo-Datengrenze müssen sichtbar bleiben.
- Annahme für den ersten Schnitt: Interaktionen arbeiten nur mit flüchtigen, vorgegebenen Demo-Daten und haben keine externe Verbindung.
- Offene Detailentscheidung: Gewichtung zwischen geführter Erklärung und frei erkundbaren Beispieldaten; für den ersten umsetzbaren Schnitt wird eine interaktive Beispielansicht angenommen.
