# Akzeptanzkriterien: Navigationsstruktur Stammdaten und Zuordnungen

Grundlage: Prinzipien 3, 5 und 11 des UX-Skills (Transaktionsgrenze, Fachbegriffe statt Mechanismusbegriffe, Tabs nur fuer Facetten am selben Ort, Navigation fuer Ortswechsel).

## Zielstruktur
| Ebene | Darstellung |
| --- | --- |
| Bereich | Navigationspunkte der Seitenleiste: Stammdaten, Gruppenmitglieder, Rolleninhalte, Berechtigungen, Zugriffe pruefen, Demo-Objekte; Gruppe SYSTEM: Aenderungshistorie, Administration |
| Objekttyp (nur Stammdaten) | Tab-Leiste: Benutzer, Gruppen, Rechte, Rollen |
| Objektinstanz | Master-Detail (Gruppenmitglieder, Rolleninhalte), Liste (Stammdaten) |

- Bisheriger Navigationspunkt "Datensaetze" wird zu "Stammdaten"; bisheriger Navigationspunkt "Beziehungen" entfaellt und wird in "Gruppenmitglieder" und "Rolleninhalte" aufgeloest.
- Die Namen "Gruppenmitglieder" und "Rolleninhalte" unterscheiden die Aufgabe von den Stammdaten-Tabs "Gruppen" und "Rollen" (Namenskollision vermieden).
- Navigationstiefe: eine Ebene in der Seitenleiste plus Tabs nur unter Stammdaten; keine verschachtelten Tabs.

## Story 1: Stammdaten ueber Tabs statt Auswahlliste
Als Verwaltungsnutzer moechte ich unter "Stammdaten" Benutzer, Gruppen, Rechte und Rollen ueber eine Tab-Leiste wechseln, damit ich alle Objekttypen sichtbar vor mir habe und nicht ueber ein Dropdown suchen muss.

- **Given** der Navigationspunkt "Stammdaten" ist offen, **then** gibt es keine Auswahlliste "Eintraege verwalten"; Benutzer, Gruppen, Rechte und Rollen stehen als Tabs in einer eigenen Leiste ueber die gesamte Inhaltsbreite, visuell vom Panel getrennt und nicht wie Aktionsbuttons gestaltet.
- **Given** ein Tab ist aktiv, **then** sind Auswahl und zugehoeriges Panel semantisch (`tablist`, `tab`, `aria-selected`, `aria-controls`, `tabpanel`) und visuell erkennbar. Pfeiltasten, Pos1 und Ende bewegen zwischen den Tabs und waehlen den Tab; Tab-Reihenfolge nutzt nur den aktiven Tab (roving tabindex).
- **Given** der Navigationspunkt "Stammdaten" wird ohne Tab-Angabe geoeffnet, **then** ist "Benutzer" aktiv.
- **Given** die vier Stammdatenlisten wurden erfolgreich geladen, **then** zeigt jeder Tab die Anzahl in Klammern am Namen (z. B. "Benutzer (2)"); bis zum erfolgreichen Laden steht nur der Tabname, nicht eine vorgetaeuschte Null.
- **When** ich einen anderen Tab waehle, **then** wechseln Liste und Anlegen-Formular auf den gewaehlten Objekttyp; der aktive Tab bleibt mit Anzahl benannt und sein `tabpanel` erhaelt den zugänglichen Namen vom Tab. Ladezustand, Leerzustand und Fehlerzustand gelten je Tab.
- **When** ich Stammdaten aktualisiere oder einen Eintrag anlege bzw. loesche, **then** werden die betroffenen Tab-Anzahlen aktualisiert; eine fehlgeschlagene Nebenabfrage zeigt keine falsche Anzahl.
- **Given** ungespeicherte Eingaben in einem Anlege- oder Bearbeitungsformular, **when** ich den Tab wechsle, **then** erscheint die bestehende Warnung vor dem Verwerfen; bei Abbruch bleiben Tab und Eingaben erhalten.
- **Given** ich wechsle den Tab, **then** gibt es einen eigenen Adresszustand (`#masterdata/users`, `#masterdata/groups`, `#masterdata/rights`, `#masterdata/roles`); Kopieren der Adresse oeffnet denselben Tab, Browser-Zurueck/Vorwaerts wechselt zwischen den Tabs und nutzt dieselbe Warnung vor dem Verwerfen.
- **Then** bleiben die Funktionen Anlegen, Bearbeiten, Loeschen mit Bestaetigung und Aktualisieren unveraendert.

## Story 2: Zuordnungen in eigenen Aufgabenansichten
Als Verwaltungsnutzer moechte ich Gruppenmitglieder und Rolleninhalte als eigene Navigationspunkte oeffnen, damit ich Mitgliedschaften und Rolleninhalt direkt als getrennte Aufgaben erreiche.

- **Given** die Seitenleiste, **then** gibt es die Navigationspunkte "Gruppenmitglieder" und "Rolleninhalte" und keinen Punkt "Beziehungen". Die Ueberschrift der Ansicht und der aktuelle Navigationspunkt tragen denselben Namen.
- **Given** "Gruppenmitglieder" ist offen, **then** gibt es keine Tab-Leiste "Beziehungstyp"; Master-Liste der Gruppen, Detail mit Mitgliedern, Suche, Hinzufuegen, Entfernen mit Rueckgaengig und Hervorhebung neuer Eintraege verhalten sich wie bisher fuer Gruppen.
- **Given** "Rolleninhalte" ist offen, **then** verhalten sich Master-Liste der Rollen, direkte Rechte, enthaltene Rollen, gemeinsame Rechte-/Rollen-Suche, Systemrollen-Schutz, Drill-down und "Zurueck zur vorherigen Rolle" wie bisher fuer Rollen.
- **When** ich zwischen "Gruppenmitglieder" und "Rolleninhalte" navigiere, **then** werden Auswahl, Suchbegriffe, Rueckgaengig-Zeile, Hervorhebung und Hinweise der jeweils anderen Ansicht nicht uebernommen.
- **Given** keine Gruppen bzw. Rollen vorhanden sind, **then** verweist der Leerzustand auf den Bereich "Stammdaten" (nicht "Datensaetze").
- **Given** ich oeffne `#group-members` oder `#role-contents` direkt, **then** wird die passende Ansicht angezeigt; Browser-Zurueck/Vorwaerts und die Warnung vor dem Verwerfen ungespeicherter Eingaben gelten wie bei den uebrigen Abschnitten.
- **Given** die bisherigen Adressen `#records` und `#relationships` (Lesezeichen), **then** oeffnen sie "Stammdaten" bzw. "Gruppenmitglieder".

## Story 3: Fachbegriffe statt Mechanismusbegriffe
- **Then** erscheinen "Datensaetze", "Datensatz", "Beziehungen" und "Beziehungstyp" nicht mehr als Navigations-, Tab-, Gruppen- oder Ueberschriftsnamen; stattdessen Fachbegriffe (Stammdaten, Gruppenmitglieder, Rolleninhalte, Objektname im Singular/Plural).
- **Then** tragen optionale Beschreibungen der Navigationspunkte nur eigenstaendigen Aufgabenkontext bei, der nicht bereits durch Titel und sichtbare Arbeitsansicht vermittelt wird. Fuer "Stammdaten" entfaellt die Beschreibung, weil die Tabs Benutzer, Gruppen, Rechte und Rollen die verfuegbaren Objekttypen nennen. Beschreibungen fuer Gruppenmitglieder und Rolleninhalte bleiben erhalten, solange sie zusaetzlichen Aufgabenkontext vermitteln.

## Story 4: Aenderungshistorie der aktuellen Demo-Laufzeit
Als lokale Demo-Nutzerin moechte ich protokollierte Aktivitaeten in zeitlicher Reihenfolge ansehen und bei Bedarf weitere laden, damit ich juengste Vorgaenge der aktuellen Laufzeit nachvollziehen kann.

**Annahme und Grenze:** Die Ansicht zeigt die vorhandenen Audit-Ereignisse mit Zeitpunkt, Principal, Aktion, Ziel und Ergebnis. Sie zeigt keine Vorher-/Nachher-Diffs und garantiert keine Vollstaendigkeit ueber die begrenzte aktuelle InMemory-Laufzeit hinaus.

- **Given** die Seitenleiste, **then** gibt es in der Gruppe SYSTEM einen Navigationspunkt "Aenderungshistorie"; er oeffnet eine eigene Adresse und Ansicht mit derselben Hauptueberschrift, nicht einen Tab oder Wertwahlschalter.
- **Given** eine nicht angemeldete oder nicht administrativ berechtigte Person, **when** sie die Historienroute aufruft, **then** erhaelt sie keine Audit-Ereignisse. Die Berechtigung wird serverseitig anhand der Bibliotheksentscheidung geprueft.
- **Given** mindestens ein Ereignis ist verfuegbar, **when** die Ansicht erfolgreich geladen wird, **then** erscheinen hoechstens 20 Ereignisse, neueste zuerst. Bei gleichen Zeitstempeln bleibt die Reihenfolge stabil.
- **When** die Nutzerin "Mehr laden" aktiviert und weitere Ereignisse verfuegbar sind, **then** werden bis zu 20 weitere, aeltere Ereignisse angehaengt; bereits angezeigte Ereignisse bleiben erhalten und erscheinen nicht doppelt.
- **Given** keine weiteren Ereignisse, **then** ist "Mehr laden" nicht mehr verfuegbar und das Ende der aktuellen Historie wird verstaendlich mitgeteilt.
- **Given** der Verlauf ist leer, **then** erscheint nach erfolgreichem Laden ein verstaendlicher Leerzustand. Beim initialen Laden erscheint stattdessen ein Ladezustand; bei Fehler ein verstaendlicher Fehler mit erneutem Ladeversuch.
- **Given** ein Fehler beim Nachladen, **then** bleiben bereits geladene Ereignisse sichtbar und erneut ladbar; der Fehler wird fuer Assistenztechnik angekuendigt.
- **Then** bleiben die Daten auf hoechstens 10.000 Ereignisse der aktuellen Runtime begrenzt, werden beim Reset verworfen und beim Prozessende verloren. Die Ansicht behauptet weder dauerhafte noch vollstaendige Protokollierung.
- **Then** werden nur vorhandene Audit-Felder angezeigt; Passwoerter, Tokens, Hashes, rohe technische IDs und nicht vorhandene Vorher-/Nachher-Daten werden nicht offengelegt.
- **Then** sind Navigation und "Mehr laden" per Tastatur bedienbar; Ereignisse bleiben bei schmalen Viewports und 200-%-Zoom lesbar, ohne Inhalte zu entfernen.

## Unveraenderte Kriterien
- Alle Kriterien aus `../relationship-stable-layout/acceptance-criteria.md` zu Layoutstabilitaet, Rueckmeldung, Administration, Abfrage-Leuchte und Responsive Sichtbarkeit gelten weiter; Story 1 (Tab-Leiste) und Story 5 (Tab-Abstand) dort gelten jetzt fuer die Stammdaten-Tabs.
- Alle Funktionen bleiben ueber alle Viewports verfuegbar; die Tab-Leiste darf umbrechen oder scrollen, nie Tabs verbergen.
- Die Aenderungshistorie ist schreibgeschuetzt, nur fuer Security-Administratoren sichtbar und gehoert zur Gruppe SYSTEM.

## Verifikation
- Komponententests: Tab-Semantik und Tastatur der Stammdaten-Tabs, kein Select "Eintraege verwalten", Tab-Wechsel mit Warnung vor Verwerfen, Adresszustand je Tab und Legacy-Adressen, getrennte Navigationspunkte Gruppenmitglieder/Rolleninhalte ohne Tab-Leiste und ohne uebernommenen Zustand.
- Bestehende Zuordnungstests laufen unveraendert in den neuen Ansichten.
- `npm test -- --run`, `npm run typecheck`, `npm run build` in `web-admin/frontend/`.
- Nicht automatisiert pruefbar (jsdom): echte Layoutgeometrie, Responsive-Umbruch der Tab-Leiste, Zoom, Screenreader, Kontrast.
