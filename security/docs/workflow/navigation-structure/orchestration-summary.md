# Workflow: Navigationsstruktur Stammdaten und Zuordnungen

## Auftrag und Status
- Auftrag: Navigationspunkte "Datensaetze" und "Beziehungen" nach den verfeinerten UX-Regeln (Prinzipien 3, 5, 11) umbauen: "Datensaetze" wird "Stammdaten" mit Tabs statt Auswahlliste, "Beziehungen" wird in eigene Navigationspunkte aufgeloest.
- Status: umgesetzt und verifiziert (Frontend); manuelle Browserpruefung offen.
- Ablauf: kleinster passender Ablauf (keine Strategiephase; Design ergibt sich aus der im Gespraech getroffenen Entscheidung des Nutzers).

## Entscheidungen und Annahmen
- Navigationspunkte: Stammdaten, Gruppenmitglieder, Rolleninhalte, Berechtigungen, Zugriffe pruefen, Demo-Objekte; SYSTEM: Administration.
- Annahme: "Gruppenmitglieder" und "Rolleninhalte" als Namen, damit sie sich von den Stammdaten-Tabs "Gruppen" und "Rollen" nach Aufgabe unterscheiden (Namenskollision, Prinzip 11).
- Annahme: Stammdaten bleiben vier gleichrangige Tabs (kein Cluster "Subjekte"/"Berechtigungen"); ob diese Fachbegriffe fuer die Nutzer tragen, ist eine offene Produktfrage.
- Annahme: Der Tab-Zustand der Stammdaten ist adressierbar (`#masterdata/<typ>`); alte Adressen `#records`/`#relationships` leiten auf Stammdaten bzw. Gruppenmitglieder.
- Die Funktionen (Anlegen, Bearbeiten, Loeschen, Zuordnen, Rueckgaengig, Drill-down) bleiben unveraendert; es aendert sich nur die Informationsstruktur.

## Phasen
| Phase | Status | Ergebnis |
| --- | --- | --- |
| Anforderungen | abgeschlossen | `acceptance-criteria.md` |
| Umsetzung | abgeschlossen | `@frontend-developer`: Navigation, Stammdaten-Tabs mit Adresszustand, getrennte Zuordnungsansichten, Fachbegriffe, Tests (74). |
| Verifikation | abgeschlossen | Siehe Checks. |

## Artefakte
- `security/docs/workflow/navigation-structure/acceptance-criteria.md`
- `security/docs/workflow/navigation-structure/orchestration-summary.md`
- Geaendert: `web-admin/frontend/src/web-admin.tsx`, `style.css`, `web-admin.test.tsx`; Hinweise in `security/docs/workflow/relationship-stable-layout/acceptance-criteria.md`; Strukturregel in `AGENTS.md`.

## Uebergaben
- `@frontend-developer`: Umsetzung gemaess Akzeptanzkriterien; Abweichungen: Stammdaten sind ein Panel mit Tab-Leiste und umschliessendem Tabpanel (keine zweite Card), Sidebar-Klick auf Stammdaten oeffnet den zuletzt benutzten Tab, leere Adresse fuehrt zu Stammdaten/Benutzer, Tab-Leiste umbricht unter 480 px.

## Checks (selbst ausgefuehrt in `web-admin/frontend/`)
- `npm test -- --run`: 74 von 74 Tests bestanden.
- `npm run typecheck`: erfolgreich.
- `npm run build`: erfolgreich.
- `git diff --check`: keine Whitespace-Fehler.
- Suche in `src/`: "Datensatz", "Datensaetze", "Beziehungen", "Beziehungstyp", `relationship-tabs`, "Eintraege verwalten" nur noch in negativen Test-Assertions.

## Nicht verifiziert
- Browserlayout (Tab-Leiste ueber Card-Breite, Abstand zur Ueberschrift, Umbruch), Zoom, Screenreader, Fokus-Sichtbarkeit, Kontrast.
- Echtes Browser-Zurueck bei abgebrochenem Wechsel mit Dirty-Formular (`history.forward()`) nur unter jsdom getestet; E2E nicht ausgefuehrt.
- Server-Seite und Bibliothek unberuehrt, deren Tests nicht gelaufen.
