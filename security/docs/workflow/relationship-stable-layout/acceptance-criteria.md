# Akzeptanzkriterien: stabile Beziehungen-Oberflaeche

> Hinweis (Navigationsumbau): Der Navigationspunkt "Beziehungen" existiert nicht mehr. Gruppen und Rollen sind eigene Navigationspunkte "Gruppenmitglieder" und "Rolleninhalte"; die Tab-Leiste gehoert jetzt zu "Stammdaten" (Benutzer, Gruppen, Rechte, Rollen). Massgeblich ist `../navigation-structure/acceptance-criteria.md`. Story 1 und Story 5 gelten sinngemaess fuer die Stammdaten-Tabs; die uebrigen Kriterien zu Master-Detail, Hinzufuegen, Rueckgaengig und gemeinsamer Suche gelten unveraendert in den Ansichten "Gruppenmitglieder" und "Rolleninhalte".

## Story 1: Tab-Leiste eindeutig von Aktionen unterscheiden
Als Verwaltungsnutzer moechte ich die Umschaltung zwischen Objekttypen klar als Tab-Leiste erkennen, damit ich die Sichten nicht mit Aktionen im Inhalt verwechsle.

### Given / When / Then
- **Given** die Stammdaten-Ansicht ist sichtbar, **when** ich Benutzer, Gruppen, Rechte oder Rollen betrachte, **then** stehen alle Tabs in einer eigenen Leiste ueber die gesamte Inhaltsbreite, visuell vom Panel getrennt und nicht wie Aktionsbuttons gestaltet.
- **Given** ein Tab ist aktiv, **then** sind Auswahl und zugehoeriges Panel semantisch und visuell erkennbar; Tastaturnavigation und bestehende ARIA-Tab-Semantik bleiben erhalten.

## Story 2: Zuordnungen ohne Springen verwalten
Als Verwaltungsnutzer moechte ich Hinzufuege-Steuerung und Aktion an einem festen Ort haben und neue Ergebnisse direkt darunter sehen, damit wiederholte Eingaben schnell und ohne unbeabsichtigte Klicks moeglich sind.

### Given / When / Then
- **Given** eine Gruppe oder Rolle ist ausgewaehlt, **then** steht das Hinzufuege-Formular vor den Listen. Suchfeld und kompakter Hinzufuegen-Button stehen nebeneinander; der Button steht rechts.
- **When** ich suche oder Treffer angezeigt werden, **then** bleibt die Position des Hinzufuegen-Buttons stabil. Treffer duerfen die Listenansicht nicht nach unten verschieben und bleiben tastaturbedienbar.
- **When** eine Zuordnung erfolgreich hinzugefuegt wird, **then** steht sie am Anfang der zugehoerigen Liste mit einer zusaetzlichen textlichen Hervorhebung; sie wird auch fuer assistive Technik angesagt. Bestehende Eintraege stehen darunter.
- **When** eine Zuordnung entfernt wird, **then** erscheint die Rueckgaengig-Aktion als erste, abgesetzte Zeile der passenden Liste; sie ist an die letzte Aktion gebunden, verschwindet nach Reload und nach einer neuen passenden Aktion.
- **Given** ein schmales Viewport oder reduzierte Bewegung, **then** bleiben Inhalte erreichbar und lesbar; die Aktion erfordert keine Animation.
- **Given** ein beliebiges Geraet oder Viewport, **then** bleiben alle Funktionen, Navigationspunkte, Hinweise sowie Master- und Detailinhalte vorhanden. Responsive Verhalten aendert nur Anordnung, Umbruch oder Scrollverhalten, blendet aber keine Inhalte aus.
- **Given** eine Gruppe oder Rolle ist ausgewaehlt, **when** ich ihre Zuordnungen betrachte, **then** bleiben Master-Liste und Detail gleichzeitig sichtbar. Auf schmalen Viewports stehen sie untereinander; eine Auswahl blendet keines der beiden Bereiche aus.
- **Then** gibt es keine Aktion "Zurueck zu Gruppen" oder "Zurueck zu Rollen" und keinen dazugehoerigen schmalen Ansichtsstatus. Der Drill-down in verschachtelte Rollen und "Zurueck zur vorherigen Rolle" bleiben erhalten.

## Story 3: Seltene Systemaktionen bewusst ausführen
Als Verwaltungsnutzer moechte ich den Demo-Zustand nur ueber einen separaten Administrationsbereich zuruecksetzen, damit die weitreichende Aktion nicht im regulaeren Arbeitsfluss liegt.

### Given / When / Then
- **Given** ich arbeite in einer Fachansicht, **then** gibt es dort keinen Reset-Button und keine Reset-Aktion am Seitenende.
- **When** ich den separaten Navigationspunkt "Administration" oeffne, **then** sehe ich dort eine Erklaerung der Folgen und den Reset-Button.
- **When** ich den Reset-Button betaetige, **then** bleibt die bestehende ausdrueckliche Bestaetigung erhalten. Abbrechen stellt den Fokus auf den ausloesenden Button zurueck.
- **Given** ungespeicherte Eingaben in einem Fachformular, **when** ich zu Administration wechsle, **then** greift weiterhin die bestehende Warnung vor dem Verwerfen der Eingaben.
- **Given** ich oeffne `#administration` direkt oder navigiere mit Browser-Zurueck/Vorwaerts zwischen Abschnitten, **then** wird die passende Ansicht wie bei den bestehenden Abschnitten angezeigt; ein Dirty-Form-Dialog schuetzt auch diese Navigation und bewahrt bei Abbruch die Eingaben.
- **Given** ein beliebiger Viewport, **then** bleiben alle Navigationspunkte, die Aufgabenkennzeichnung und der Hinweis zum lokalen/fluechtigen Zustand sichtbar und erreichbar. Umbruch oder Scrollen darf Navigationselemente nicht verstecken.

## Story 4: Rechte und Rollen gemeinsam suchen
Als Verwaltungsnutzer moechte ich Rechte und Rollen mit einer Suche finden, damit ich vor dem Hinzufuegen nicht erst einen Zieltyp vorwaehlen muss.

### Given / When / Then
- **Given** ich bearbeite den Inhalt einer nicht geschuetzten Rolle, **then** gibt es ein Suchfeld fuer "Recht oder Rolle hinzufügen" ohne vorgeschaltete Recht/Rolle-Auswahl.
- **When** ich einen Begriff eingebe, **then** werden passende Rechte und Rollen gemeinsam mit lesbarem Typ im Namen angeboten.
- **Given** ein Recht oder eine Rolle ist bereits enthalten, **then** wird nur der Kandidat mit diesem passenden fachlichen Typ nicht angeboten.
- **Given** eine Rolle wuerde beim Hinzufuegen einen Zyklus erzeugen, **then** wird diese Rolle nicht angeboten; Zyklusfilter gelten nicht fuer Rechte.
- **When** ich ein Recht oder eine Rolle hinzufuege, **then** wird die Beziehung dem passenden Typ zugeordnet und oben in der jeweiligen getrennten Liste angezeigt.

## Abgrenzung und Entscheidungen
- Neue Eintraege werden waehrend der laufenden Ansicht oben angefuegt und hervorgehoben; nach Reload gilt wieder die Server-Reihenfolge.
- Die Liste darf sich unterhalb der stabilen Hinzufuege-Zone veraendern. Das ist bewusst, da der Hinzufuegen-Button der wiederholt verwendete Fixpunkt ist; Entfernen bleibt rueckgaengig machbar.
- Das Suchfeld und der kompakte Button bilden eine Zeile, wo es der Viewport zulaesst. Auf schmalen Viewports darf die Zeile umbrechen.
- Rueckgaengig-Feedback wird bei den passenden Listeneintraegen nahe am Hinzufuege-Bereich angezeigt, statt ausserhalb der Liste einen permanenten Platz zu reservieren.
- Die seltene, weitreichende Aktion "Zustand zuruecksetzen" liegt in einer separaten Administrationsansicht, nicht in der Aufgaben-Navigation oder Fachansicht. Die bestehende Bestaetigung bleibt zusaetzlich erhalten.
- Das getrennte Anzeigen von direkten Rechten und enthaltenen Rollen bleibt erhalten; nur die vorgeschaltete Typauswahl fuer die Suche entfaellt.
- Ueber Viewports hinweg bleibt der Funktionsumfang gleich; nur Layout und Anordnung duerfen responsiv wechseln.

## Story 5: Tab-Abstand und globale Inhaltsstruktur
Als Verwaltungsnutzer moechte ich einen klaren Abstand zwischen der Abschnittsueberschrift und der Tab-Leiste, damit beide nicht visuell zusammenkleben.

### Given / When / Then
- **Given** die Stammdaten-Ansicht wird angezeigt, **then** ist zwischen der Panel-Ueberschrift und der Tab-Leiste ein sichtbarer, konsistenter Abstand; die Tab-Leiste bleibt ueber die Card-Inhaltsbreite abgesetzt.
- **Given** ein Viewport wird schmaler, **then** bleibt der Abstand erhalten und die Tabs bleiben erreichbar.

## Story 6: Zugriffsergebnis am Abfrageausloeser erkennen
Als Verwaltungsnutzer moechte ich das Ergebnis von "Ist der Zugriff erlaubt?" direkt bei "Abfrage ausfuehren" als kurz aufleuchtende Leuchte sehen, damit ich nicht zum Seitenende scrollen muss.

### Given / When / Then
- **Given** die Fragestellung "Ist der Zugriff erlaubt?" ist gewaehlt, **then** bleibt neben dem Abfrage-Button eine graue, nicht leuchtende Leuchte an ihrer festen Position sichtbar.
- **When** die Abfrage erfolgreich beantwortet wird, **then** leuchtet sie unmittelbar gruen bei erlaubt oder rot bei nicht erlaubt und blendet innerhalb von zwei Sekunden wieder auf grau aus.
- **When** ich eine Eingabe oder Fragestellung aendere, **then** wird ein vorheriges Leuchtergebnis sofort zurueckgesetzt. Ein fehlgeschlagener oder veralteter Request darf kein Ergebnis anzeigen.
- **When** ich nach einer vorherigen Abfrage erneut abfrage, **then** startet die Leuchte auch bei gleichem Ergebnis erneut.
- **Given** assistive Technik oder reduzierte Bewegung, **then** wird der Status zugaenglich als Text angesagt und nicht durch Farbe allein vermittelt; bei reduzierter Bewegung bleibt die Ergebnisfarbe bis zur naechsten Eingabeaenderung bestehen.
- **Given** eine andere Fragestellung ist gewaehlt, **then** bleiben deren bisherigen Ergebnislisten unveraendert.

## Story 7: Abhaengige Abfragefelder ohne Layoutsprung bedienen
Als Verwaltungsnutzer moechte ich Objekt-abhaengige Rechte und Rollen erst hinter der Objektauswahl sehen, damit ein gerade bedientes Feld nicht nach unten springt.

### Given / When / Then
- **Given** eine Abfrage benoetigt Benutzer/Gruppe, Objekt und Recht/Rolle, **then** erscheinen sie in dieser Abhaengigkeitsreihenfolge.
- **When** ich ein Objekt auswaehle und die zugehoerigen Rechte/Rollen geladen werden, **then** wird das Feld samt Lade-, Leer- oder Fehlerzustand unterhalb des Objekts eingeblendet. Das Objekt und zuvor bediente Felder behalten ihre Position.
- **Given** die Abfrage benoetigt die Felder, **then** ist jedes Feld nach seinen eigenen Voraussetzungen bedienbar; nur die Abfrageaktion wartet auf Vollstaendigkeit aller notwendigen Eingaben.
- **Given** "Welche Benutzer haben dieses Recht fuer das Ziel?" ist gewaehlt, **then** steht das Ziel vor Recht/Rolle. Bei Fragestellungen ohne Ziel bleibt die fachlich passende Feldreihenfolge erhalten.

## Story 8: Sidebar-Gruppen durch Abstand erkennbar machen
Als Verwaltungsnutzer moechte ich erkennen, dass "SYSTEM" den Navigationspunkt "Administration" gruppiert, damit die Systemnavigation nicht zur vorherigen Aufgabenliste zu gehoeren scheint.

### Given / When / Then
- **Given** die Sidebar wird angezeigt, **then** ist der Abstand oberhalb von "SYSTEM" sichtbar groesser als der Abstand zu "Administration" darunter.
- **Given** die Navigation bricht auf schmalen Viewports um, **then** bleibt diese Gruppierung durch dieselbe klare Abstandsbeziehung erkennbar.

## Responsive Sichtbarkeit
- **Given** ein Viewport unter 900 CSS-Pixeln, **then** bleiben das Sidebar-Label "AUFGABEN" und der Hinweis zum lokalen/fluechtigen Zustand sichtbar; Navigation und Hinweis duerfen umbrechen oder scrollen, aber nicht mit `display: none` entfallen.
- **Given** ein beliebiger Viewport, **then** wird kein fachlicher Abschnitt, Listeninhalt, Detailbereich oder Bedienfunktion responsiv verborgen.

## Verifikation
- Komponententests fuer Tab-Semantik, Formular-vor-Liste, Hinzufuegen an Listenanfang samt Textmarker sowie Rueckgaengig-Zeile an der Listenspitze.
- Komponententests fuer Administration-Direktzugriff/Navigation, Reset nur dort, Folgenbeschreibung, gezielte Bestaetigung, Abbruch-Fokuswiederherstellung und Dirty-Form-Schutz.
- Komponententests, die Master und Detail gemeinsam nach Auswahl, fehlende "Zurueck zu Gruppen/Rollen"-Aktionen und den erhaltenen Rollen-Drill-down belegen.
- Komponententests fuer gemeinsame Rechte-/Rollen-Suche, lesbare Typkennzeichnung, typgerechtes Hinzufuegen in getrennte Listen sowie passende Duplikat- und Rollen-Zyklusfilter.
- Komponententests fuer Leuchte vor/nach Abfrage, beide Ergebnisse, erneute Abfrage, Eingabe-Reset, veraltete Antwort, accessible live status, Reihenfolge und Disabled-Zustaende der Query-Felder.
- Responsive Styles darauf pruefen, dass weder "AUFGABEN" noch lokaler Hinweis noch Master-/Detailbereiche durch `display: none` verborgen werden.
- Frontend-Test, Typecheck und Build gemaess `web-admin/frontend/package.json`.
- Visuelle Trennlinie, Overlay-Position, Tastaturbedienung im Browser, Responsive-Layout, Zoom, Screenreader und Kontrast manuell pruefen oder als nicht verifiziert ausweisen.
- Die Leuchte ist auf Nutzerwunsch rot/gruen ohne sichtbare Text- oder Symbolalternative und fadet nach zwei Sekunden aus. Diese visuelle Farbcodierung und Fluessigkeit wird als bewusst angenommene UX-Abweichung protokolliert; fuer Screenreader bleibt ein textlicher Live-Status erhalten, reduzierte Bewegung haelt die Ergebnisfarbe sichtbar.
