# Story: Konsistente Bedienung der Web-Admin-Ansichten

## Zweck und Nutzen

Verwaltungsnutzer sollen die vorhandenen Web-Admin-Aufgaben sicher und ohne vermeidbare Verwechslungen erledigen können. Die Ansichten erhalten eine gemeinsame Aufgaben-, Sprach- und Interaktionshierarchie, ohne neue Fachfunktionen oder Bibliotheksregeln einzuführen.

## Story-Text

Als Verwaltungsnutzer möchte ich alle bestehenden Web-Admin-Ansichten nach gemeinsamen Aufgaben-, Sprach- und Interaktionsregeln vorfinden, damit ich Verwaltungsaufgaben sicher und ohne vermeidbare Verwechslungen erledigen kann.

## Priorität und Abgrenzung

**Priorität:** P1 – Querschnittliche Qualitätsverbesserung für Authentifizierung, Datenpflege und Autorisierungsaufgaben.

**Scope IN:** Anmeldung und erforderlicher Passwortwechsel; Datensätze; Beziehungen; Berechtigungen; Zugriffsabfragen; Demo-Objekte; Administration; Lade-, Leer-, Erfolgs-, Fehler- und Bestätigungszustände; passende Komponenten-/Frontendtests.

**Scope OUT:** Neue Fachfunktionen, Verwaltungsbereiche oder Abfragearten; Backend-, API-, Authentifizierungs- oder Autorisierungsänderungen; Änderungen an der Bibliothekslogik; Umbau des getrennten React-Showcases.

**Annahme:** Die verbindlichen UI-/Web-Regeln aus Root-`AGENTS.md`, `security/AGENTS.md` und `.opencode/skills/ui-ux-interaction-standards/SKILL.md` sind die gemeinten neuen Designrichtlinien. Vorhandene Produktentscheidungen und Fachabläufe bleiben erhalten.

## Akzeptanzkriterien

### Aufgaben und konsistente Orientierung

- **Given** ich öffne eine bestehende Ansicht oder einen ihrer Formularzustände, **then** sind Zweck, betroffene Aufgabe und nächste sinnvolle Aktion anhand verständlicher Überschrift, Beschreibung und Aktionsbezeichnung erkennbar.
- **Given** eine Ansicht enthält mehrere fachliche Bereiche, **then** sind Abschnitte, Gruppenlabels und zugehörige Inhalte durch eine konsistente visuelle Hierarchie und ausreichenden Abstand klar einander zugeordnet, auch nach responsivem Umbruch.
- **When** ich eine Formularänderung speichere oder abbreche, **then** sind Wirkung der primären Aktion und sichere Abbruchmöglichkeit eindeutig; ungespeicherte Eingaben werden nicht stillschweigend bei Navigation oder Kontextwechsel verworfen.
- **Then** bestehende Aufgaben, Navigationspunkte und fachliche Abläufe bleiben erhalten; seltene, weitreichende Reset-Aktionen bleiben ausschließlich in Administration.

### Fachliche Sprache und Auswahl

- **Given** ich wähle Personen, Gruppen, Rechte, Rollen oder Demo-Objekte in Beziehungen, Berechtigungen oder Abfragen aus, **then** sind sichtbare Felder und Treffer fachlich lesbar und bei Bedarf durch verständliche Typ- oder Kontextbezeichnungen unterscheidbar.
- **Then** technische IDs, UUIDs, API-/Datenbankfeldnamen und interne Schlüssel erscheinen weder als Formularwert noch als sichtbare Beschreibung oder Auswahloption.
- **Given** eine Auswahl ist groß oder dynamisch, **then** kann ich sie über lesbaren Text suchen; Lade-, Leer- und Fehlerzustände nennen einen verständlichen Zustand und, wo passend, einen nächsten Schritt.

### Rückmeldungen, Validierung und Schutz

- **Given** ich sende unvollständige oder ungültige Formulardaten ab, **then** wird das betroffene Feld verständlich und inline als fehlerhaft bezeichnet; die Meldung ist zugänglich mit dem Feld verknüpft und der Fokus führt zum ersten ungültigen Feld.
- **Given** Daten werden geladen oder eine Mutation läuft, **then** ist der Zustand wahrnehmbar und assistiven Technologien zugänglich; eine ausstehende Mutation kann nicht versehentlich doppelt ausgelöst werden.
- **When** eine Aktion fehlschlägt, **then** werden keine technischen Ausnahmen, Stacktraces, Infrastrukturdetails oder Geheimnisse gezeigt; fachlich sichere Eingaben bleiben erhalten.
- **Given** eine destruktive oder breit wirkende Aktion erfordert Bestätigung, **then** nennt die Bestätigung das betroffene fachliche Objekt bzw. die Auswahl und die wesentliche Folge und ermöglicht einen sicheren Abbruch. Häufige fachliche Zuordnungsänderungen erhalten keine pauschale Bestätigung.

### Bedienbarkeit und Responsivität

- **Given** ich bediene die Oberfläche per Tastatur, **then** sind Navigation, Auswahl, Formulare und Aktionen in logischer Reihenfolge erreichbar, der Fokus ist sichtbar und Dialogfokus wird sinnvoll verwaltet und zurückgegeben.
- **Given** ein Viewport ist schmal oder auf 200 % vergrößert, **then** bleiben Inhalt, Navigation, lokale Flüchtigkeitshinweise, Master-/Detailbereiche und Aktionen verfügbar; Umbruch und Scrollen dürfen sich ändern, Inhalte/Funktionen werden nicht verborgen oder abgeschnitten.
- **Then** Status- und Fehlerinformationen sind nicht ausschließlich durch Farbe erkennbar.

### Eng begrenzte Produktentscheidung für die Zugriffsergebnis-Leuchte

- **Given** in „Zugriffe prüfen“ ist „Ist der Zugriff erlaubt?“ gewählt, **then** bleibt die Ergebnis-Leuchte fest neben „Abfrage ausführen“ und zeigt ein erfolgreiches Ergebnis ausschließlich durch Rot oder Grün, ohne sichtbare Text- oder Symbolalternative.
- **When** eine Abfrage erfolgreich beantwortet wird, **then** leuchtet sie unmittelbar auf und fadet nach zwei Sekunden auf Grau aus; ein fehlgeschlagener oder veralteter Aufruf zeigt kein Ergebnis, und eine relevante Eingabeänderung setzt ein Ergebnis zurück.
- **Then** bleibt der textliche Live-Status für assistive Technik verfügbar; bei reduzierter Bewegung bleibt die Ergebnisfarbe bis zur nächsten relevanten Eingabeänderung bestehen.
- **Then** gilt diese explizite Abweichung ausschließlich für diese Leuchte und wird nicht auf andere Statusanzeigen übertragen.

## Prüfansatz

Komponententests für sichtbare Aufgaben/Labels, Validierung und Status, Bestätigungen, IDs-freie sichtbare Auswahl, Tastatur-/Fokusverhalten sowie bestehende Sonderfälle; bestehende Tests für Beziehungen und Zugriffsergebnis-Leuchte bleiben gültig. Ergänzend Typecheck und Frontend-Build. Visuelle Prüfung mit Browser, Zoom, Screenreader, Kontrast und echten Viewports wird als manuell erforderlich ausgewiesen, falls sie nicht tatsächlich durchgeführt werden kann.
