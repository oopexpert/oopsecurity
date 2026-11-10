# Technischer Umsetzungsplan: Web-Admin-UI-Konsistenz

## Status und Umfang

- Story-Grundlage: `story.md`.
- Umfang: vorhandene React-Ansichten in `web-admin/frontend/src/web-admin.tsx` und `style.css`, dazu passende Frontendtests.
- Keine Backend-, API-, Bibliotheks- oder Showcase-Änderungen.
- Bereits vorhandene Arbeitsbaumänderungen bleiben erhalten. Insbesondere die Beziehungen-Stabilisierung und die Zugriffsergebnis-Leuchte mit ihrer projektspezifischen Ausnahme sind nicht zurückzunehmen.

## Bestandsinventar

1. Authentifizierung: Anmeldung (`.login-shell`, `.login-form`), Erst-Passwortwechsel (`.password-panel`).
2. Datensätze (`RecordTask`): Typwahl, Listen-/Lade-/Leer-/Fehlerzustände, Erstellen, Inline-Bearbeiten, Löschen samt Bestätigung.
3. Beziehungen (`RelationshipTask`): Gruppen-/Rollen-Tabs, Master-Detail, Suche, Einfügen/Entfernen/Undo, geschützte Rolle, Drill-down.
4. Berechtigungen (`PermissionTask`): Subjekt, Demo-Objekt, zulässige Autorität und Berechtigungsübersicht/-entfernung.
5. Zugriffsabfragen (`QueryTask`): bedingte Fragestellungen, abhängige Felder, Lade-/Leer-/Fehler-/Ergebniszustände, Zugriffsergebnis-Leuchte.
6. Demo-Objekte (`ObjectTask`): Katalog, Registrieren, gezielt bestätigter Abmeldeversuch.
7. Administration: separat platzierter, gezielt bestätigter Reset.
8. Querschnitt: Navigation/Hash-Routing, Flüchtigkeitshinweis, globale Rückmeldungen, Ladeindikatoren, Bestätigungsdialoge.

## Technische Arbeitspakete

### WP-1: Gemeinsame Form-, Aktions- und Statusmuster

- Komponenten/Formulare auf durchgängige verständliche Zweck-, Label-, Hilfetext-, Fehler- und Submit-/Abbrechen-Hierarchie prüfen.
- Native Pflicht-/Längenvalidierung behalten, wo fachlich passend; Inline-Fehler, `aria-invalid`, `aria-describedby` und Fokus auf erstes fehlerhaftes Feld für Authentifizierungs-, Editier- und andere geeignete Formulare konsistent ergänzen.
- Buttons passend als `type="button"` oder Submit kennzeichnen; laufende Mutationen mit wahrnehmbarer Busy-Rückmeldung und Doppelsendeschutz behalten.
- Anwendungsweite, gut erreichbare Fokusregeln, Kontraste, Textgrößen, Abstände und responsive Umbrüche konsistent abstimmen.
- Fachlabels und bestehende Geheimnis-/ID-Grenzen nicht verändern.

### WP-2: Gezielte Bestätigung und Auswahlbeschriftung

- Berechtigungsentfernung erhält dieselbe gezielte, zugängliche Bestätigungsdialogqualität wie Datensatzlöschung und Reset: lesbare Berechtigung und Folge, sicherer Abbruch ohne Mutation, Busy-Schutz, Fokusziel nach Abbruch/Erfolg, sichtbarer Fehler bei fehlgeschlagener Mutation.
- Demo-Objekt-Auswahl explizit mit ihrem Label verbinden; technische Typnamen dürfen nicht als Optionslabel sichtbar sein. Wenn ein Katalogeintrag keinen fachlichen Namen liefert, einen neutralen, menschenlesbaren Katalognamen verwenden.

### WP-3: Navigation, Bestätigung und Aufgabenviews

- Navigation für Tastatur und Browser-History konsistent machen, ohne Dirty-Form-Schutz, Hash-Direktzugriff, Zurück/Vorwärts oder sichtbare Navigationspunkte zu verlieren.
- Destruktive Berechtigungsentfernung analog zu bestehenden gezielten Dialogen absichern; Beziehungsmutationen und Undo bleiben häufige Fachaktionen ohne pauschale Bestätigung.
- Objekt-/Abfrage-/Berechtigungsfelder mit konkreten Laden-, Leer-, Fehler- und nächsten Schritten prüfen; keine abhängigen Felder vor ihrem Auslöser anzeigen und keine funktionsrelevante Responsive-Ausblendung einführen.
- Administration bleibt einzige Reset-Ansicht.

Navigation wird anhand der bestehenden Hash-/History-/Dirty-Schutztests überprüft, aber nicht neu architekturiert; die bestehende Implementierung deckt wesentliche Appnavigation und Direktaufrufe ab und ist für diesen UI-Auftrag kein nötiger Umbau.

## Invarianten und Risiken

- Keine sichtbaren technischen IDs oder technischen Objekttyp-Strings; Maschinenwerte dürfen intern für API-Bindung verwendet werden.
- Keine Änderung an Bibliotheksentscheidungen, Endpunkten oder Auth-/CSRF-Semantik.
- Reset bleibt selten, getrennt und gezielt bestätigt.
- Dokumentierte Ausnahme aus `security/docs/workflow/relationship-stable-layout/acceptance-criteria.md`: Zugriffsergebnis-Leuchte allein rot/grün sichtbar, Fade nach zwei Sekunden, assistive Live-Ansage persistent erreichbar, bei reduzierter Bewegung Farbe bis zur nächsten Eingabeänderung. Nicht auf andere Statusanzeigen übertragen.
- Das Arbeitsverzeichnis enthält schon Änderungen an UI/Tests/AGENTS und ein neues Workflowverzeichnis. Änderungen dürfen nicht pauschal revertiert oder als eigener Ausgangsstand ausgegeben werden.

## Verifikation

Im `web-admin/frontend`-Verzeichnis `npm run typecheck`, `npm test -- --run`, `npm run build`; vor `npm ci` laut `security/AGENTS.md` auf laufenden Vite-Prozess prüfen. Kein Server-Maven-Build erforderlich. Diff/Status vom Monorepo-Root prüfen. Tastatur, reale Viewports/Zoom, Kontrast, Screenreader und visuelle Gesamtwirkung als nicht verifiziert deklarieren, falls kein geeigneter Browser-/E2E-Lauf tatsächlich stattfindet.
