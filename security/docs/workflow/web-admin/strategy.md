# Strategiebrief: Lokal bedienbare Web-Verwaltung für `security`

## Kontext und Problem

`security` ist eine einbettbare Java-Bibliothek für Benutzer-, Gruppen-, Rollen- und objektbezogene Rechteverwaltung. Ihre fachlichen Fähigkeiten sind über `SecurityAssembly` und `SecurityUseCase` erreichbar; eine HTTP-API oder Web-Verwaltung besteht nicht. Das vorhandene React-Showcase ist eine getrennte, statische Simulation und soll weder umgewidmet noch als echte Integration dargestellt werden.

Gesucht ist eine lokale Demo-/Referenzanwendung, in der ausgewählte Verwaltungsabläufe tatsächlich durch die Java-Bibliothek ausgeführt werden. Sie nutzt den InMemory-Zustand, der nur während der Laufzeit erhalten bleibt. Sie ist keine produktive, gehostete oder für externe Nutzung vorgesehene Verwaltungsplattform.

## Nutzer und Nutzenhypothese

Primäre Nutzer sind Entwicklerinnen und Entwickler, die `security` evaluieren, sowie Personen, die die Bibliothek lokal demonstrieren oder ihre Verwaltungsfunktionen praktisch nachvollziehen möchten. Durch echte Use-Case-Aufrufe statt vorgegebener UI-Fixtures können sie fachliche Ergebnisse, Schutzregeln und Fehlerzustände unmittelbar erleben. Das soll die Einschätzung der Bibliotheksfähigkeiten und ihrer Integrationsgrenzen erleichtern.

## Domänengrenzen

- **Bibliothek:** bleibt die maßgebliche Quelle für Authentifizierung, Autorisierung, Validierung und Verwaltungsentscheidungen. Die Oberfläche darf Sicherheitsregeln nicht nachbilden oder Entscheidungen unabhängig davon treffen.
- **Lokale Web-Verwaltung:** bietet die Bedienung und Darstellung für ausgewählte Bibliotheksfunktionen; ihr Anwendungszweck und Datenbestand bleiben lokal und demonstrativ.
- **React-Showcase:** bleibt eine eigenständige statische Lern-/Erkundungsanwendung mit simulierten Beispieldaten. Keine gemeinsame Verwaltung, kein Austausch von Zustand und keine Umdeutung ihrer Ergebnisse als echte Bibliotheksentscheidungen.
- **Einbettende/hostende Anwendung:** HTTP-Anfragen und browserseitige Sitzungskontinuität werden nicht von der Bibliothek bereitgestellt. Die Bibliothek führt ihre Sitzung in einem `ThreadLocal`; eine Web-Anfrage-/Sitzungsintegration ist daher eine kritische fachliche Voraussetzung für korrekte, authentifizierte Abläufe. Dies ist kein Anspruch auf verteilte Web-Sitzungen.

## Scope IN / OUT

**IN**
- Lokale, bedienbare Verwaltungsoberfläche, die ausgewählte Benutzer-, Gruppen-, Rechte-/Rollen- und Berechtigungsabläufe tatsächlich gegen die Java-Bibliothek ausführt.
- Echte Anmeldung, Sitzungszustände und geschützte Verwaltungsaktionen im Rahmen der vorhandenen Use-Case-Fähigkeiten; Verhalten und Ergebnisse müssen den Bibliotheksregeln entsprechen.
- InMemory-Implementierung mit flüchtigem Zustand und nachvollziehbarem Start-/Zurücksetzverhalten.
- Klar erkennbare Einordnung als lokale Demo-/Referenzanwendung, einschließlich Daten- und Integrationsgrenzen.
- Schreibgeschuetzte, auf 10.000 Ereignisse begrenzte Anzeige des vorhandenen Auditverlaufs der aktuellen Laufzeit fuer angemeldete Security-Administratoren; neueste Ereignisse zuerst und seitenweises Nachladen.

**OUT**
- Produktiver oder gehosteter Einsatz, Betrieb mit realen Nutzerdaten oder produktiven Zugangsdaten.
- Dauerhafte Speicherung, PostgreSQL-Betrieb, Backup/Restore oder verteilte Web-Sitzungen.
- SSO/Identity-Provider, neue HTTP-API der Bibliothek oder Versprechen, dass die Bibliothek selbst HTTP-Authentifizierung bereitstellt.
- Audit-Abfragen ueber die Bibliotheks-API: Audit-Abfragen sind nicht Teil der dokumentierten `SecurityUseCase`-API. Eng begrenzte Ausnahme: Der lokale Web-Admin darf vorhandene Audit-Ereignisse der aktuellen InMemory-Laufzeit fuer angemeldete, administrativ berechtigte Nutzer schreibgeschuetzt anzeigen. Die Ausnahme umfasst weder Suche/Filter noch Vorher-/Nachher-Diffs, dauerhafte Speicherung oder eine vollstaendige Auditplattform.
- Ersatz, Ausbau oder Zusammenlegung mit dem statischen React-Showcase.

## Qualitätsziele und Leitplanken

- **Fachliche Korrektheit:** Mutationen, Berechtigungsprüfungen, gefilterte Lesezugriffe und Ablehnungen spiegeln die echten Bibliotheksentscheidungen wider; keine „erfolgreichen“ UI-Simulationen.
- **Sicherheit:** Anwendung auf lokale, nicht öffentlich erreichbare Nutzung begrenzen. Keine realen Geheimnisse, Tokens oder personenbezogenen Daten verwenden; Passwörter weder anzeigen noch protokollieren. Seed-/Initialpasswort und Erstlogin dürfen keinen unsicheren Standardzugang erzeugen.
- **Sitzungsintegrität:** Eine Anfrage darf nicht versehentlich als nicht authentifiziert, mit einem fremden Principal oder mit einer veralteten Sitzung verarbeitet werden. Die ThreadLocal-Grenze muss bei wechselnden HTTP-Arbeitsthreads ausdrücklich berücksichtigt werden; bis die Integrationsfrage geklärt ist, ist die Web-Anmeldung ein Scope-/Freigaberisiko.
- **Datenschutz und Transparenz:** sichtbarer Hinweis auf lokale Nutzung und Flüchtigkeit; keine Übertragung oder Speicherung außerhalb der lokalen Anwendung. Reset/Neustart und Verlust des InMemory-Zustands müssen verständlich sein.
- **Bedienbarkeit:** klare Navigation und verständliche Rückmeldungen zu Erfolg, Validierungsfehlern, fehlender Berechtigung und Anmeldung; responsiv, semantisch und tastaturbedienbar.
- **Betriebsgrenze:** keine Zusage zu Verfügbarkeit, Skalierung, Mandantentrennung oder produktiver Härtung.

## Erfolgssignale

- Ausgewählte Verwaltungsaktionen verändern tatsächlich den Zustand der InMemory-Bibliotheksinstanz und Folgeansichten zeigen deren echte Rückgaben.
- Eine abgelehnte oder nicht erlaubte Aktion wird nicht als erfolgreich dargestellt; Schutzregeln der Bibliothek bleiben wirksam.
- Anmelde-/Sitzungskontext bleibt über zusammengehörige HTTP-Anfragen korrekt, ohne Principal-Verwechslung und ohne den Eindruck einer verteilten Sitzung zu erzeugen.
- Nach Neustart oder vorgesehenem Reset ist der Zustand nachweisbar flüchtig und die Oberfläche erklärt dies verständlich.
- Nutzer können den realen Bibliotheksbetrieb von der separaten statischen Simulation und von einer produktiven Verwaltungsplattform unterscheiden.

## Fakten, Annahmen und offene Entscheidungen

**Bekannte Fakten**
- Die Bibliothek hat keine HTTP-API; `SecurityAssembly` und `SecurityUseCase` bilden den beschriebenen Weg zu den fachlichen Bibliotheksfunktionen.
- Die Standard-Implementierung kann InMemory betrieben werden; dieser Zustand ist nicht dauerhaft.
- Die Security-Sitzung ist ThreadLocal. Daraus folgt nicht automatisch ein stabiler Browser-/Web-Sitzungskontext bei HTTP-Anfragen.
- Die Bibliothek erzwingt Authentifizierung und Rechteprüfung, schützt den letzten Administrator und gibt keine Passwort-Hashes über Views zurück.
- Das React-Showcase ist statisch, simuliert Interaktionen und ist gemäß Projektregeln von echter Verwaltung getrennt zu halten.
- `AuditEvent` enthaelt Zeitpunkt, Principal, Aktion, Ziel und Ergebnis; es enthaelt keine Vorher-/Nachher-Diffs und der Bibliotheks-Use-Case bietet keine Audit-Abfrage. Die Historienansicht ist daher eine begrenzte Anzeige protokollierter Aktivitaeten der aktuellen Web-Admin-Laufzeit und verspricht weder Vollstaendigkeit noch Rekonstruktion frueherer Zustaende.

**Annahmen**
- Zweck ist Bibliotheksevaluation und lokale Demonstration, nicht operative Administration.
- „Tatsächlich bedienbar“ bedeutet ausgewählte Abläufe mit echten Bibliotheksentscheidungen; es bedeutet nicht, alle CLI-Funktionen zwingend in der Web-Oberfläche abzubilden.
- Nur fiktive Demo-Daten und ein eigens für die lokale Anwendung bestimmter Zustand werden verwendet.

**Risiken und Abhängigkeiten**
- **Kritisch:** Ohne sichere, für HTTP-Anfragen korrekte Zuordnung zwischen Browser-Sitzung und ThreadLocal-Security-Kontext können Login und geschützte Folgeaktionen nicht verlässlich funktionieren. Dies muss vor Festlegung der konkreten Web-Anmeldung geklärt werden; kein verteiltes Sessionfeature daraus ableiten.
- Der Initialzugang ist an die bestehende Seed-Admin-/Passwortregel gebunden. Ein für Web-Nutzer verständlicher und sicherer lokaler Erststart ist fachlich noch nicht entschieden.
- Flüchtiger Zustand kann bei Prozessende verloren gehen; Nutzer könnten eine erfolgreiche Änderung fälschlich für dauerhaft halten.
- Eine lokal gedachte Oberfläche könnte versehentlich im Netzwerk erreichbar werden oder mit echten Daten genutzt werden; Reichweite und Demo-Hinweise sind daher entscheidend.
- Auswahl der tatsächlich zugänglichen Funktionen muss mit den vorhandenen Use-Case-Fähigkeiten und Rechtefiltern konsistent bleiben.
- Audit-Ereignisse koennen identifizierende Principals und Zielreferenzen enthalten. Die Anzeige bleibt Security-Administratoren vorbehalten; Web-Admin-Retention und fluechtige Laufzeitgrenze muessen klar sein.

**Offene Entscheidungen**
1. Wie soll die Web-Anwendung den ThreadLocal-Sitzungskontext über HTTP-Anfragen hinweg sicher und korrekt abbilden, ohne verteilte Web-Sitzungen zu versprechen? Diese Entscheidung ist Voraussetzung für den Scope einer echten Web-Anmeldung.
2. Wie wird der Seed-Administrator beim lokalen Erststart sicher zugänglich gemacht und der verpflichtende Passwortwechsel vermittelt, ohne ein festes oder öffentlich bekanntes Standardpasswort einzuführen?
3. Welche Verwaltungsbereiche bilden den ersten nutzbaren Schnitt: vollständige Abdeckung der dokumentierten CLI-Fähigkeiten oder ein begrenzter Kern (z. B. Benutzer, Gruppen, Rollen/Rechte und Berechtigungen)?
4. Welches konkrete Start-/Reset-Verhalten soll den flüchtigen InMemory-Zustand für Nutzer nachvollziehbar machen?

**Übergabe:** @product-owner zur Klärung des ersten fachlichen Funktionsschnitts und der offenen Produktentscheidungen; insbesondere die Sitzungsintegration ist vor Stories/Umsetzung zu entscheiden.
