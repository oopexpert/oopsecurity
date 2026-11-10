# Story: Aenderungshistorie der aktuellen Demo-Laufzeit

## Zweck und Annahme

Als lokale Demo-Nutzerin mit administrativer Berechtigung moechte ich protokollierte Aktivitaeten in zeitlicher Reihenfolge ansehen und bei Bedarf weitere laden, damit ich juengste Vorgaenge der aktuellen Laufzeit nachvollziehen kann.

Die Ansicht zeigt bestehende `AuditEvent`-Eintraege (Zeitpunkt, Principal, Aktion, Ziel, Ergebnis), nicht Vorher-/Nachher-Diffs. Sie verspricht weder Vollstaendigkeit noch Rekonstruktion frueherer Zustaende.

## Prioritaet und Scope

- **Prioritaet:** P2, vorbehaltlich der ausfuehrlichen Nutzeranforderung; Scope ist eng auf den lokalen Web-Admin begrenzt.
- **IN:** Eigener Navigationsort unter SYSTEM, lesender Verlauf, neueste zuerst, 20er-Seiten mit "Mehr laden", Lade-/Leer-/Fehler-/Ende-Zustand, Admin-Autorisierung, fluechtige begrenzte Runtime-Historie.
- **OUT:** Security-Bibliotheks-API / `SecurityUseCase`-Erweiterung, Objekt-Diffs, Suche/Filter/Export, dauerhafte Aufbewahrung, produktives Audit-/Compliance-Archiv.
- **Abhaengigkeit:** Web-Admin-eigener Read-Port, da `AuditPort` nur publiziert und die SecurityAssembly ihren internen InMemory-Store nicht herausgibt.

## Akzeptanzkriterien

- **Navigation:** Die Seitenleiste fuehrt unter SYSTEM den Punkt "Aenderungshistorie". Er oeffnet eine eigene Adresse und eine Ansicht mit passender H1; es ist kein Tab oder Werteingabefeld.
- **Berechtigung:** Nicht angemeldete Nutzer und Nutzer ohne Security-Administratorberechtigung erhalten keine Ereignisdaten. Die Pruefung erfolgt serverseitig anhand der aktiven Bibliotheks-Session und Bibliotheksentscheidung.
- **Erste Seite:** Nach erfolgreichem Laden werden bis zu 20 Ereignisse angezeigt, neueste zuerst. Gleiche Zeitstempel haben eine stabile Tie-Break-Reihenfolge.
- **Mehr laden:** "Mehr laden" haengt bis zu 20 aeltere Ereignisse an, ohne bestehende zu ersetzen oder doppelt auszugeben. Es bleibt waehrend eines Requests an stabiler Stelle, zeigt einen Ladezustand und verhindert Doppelsendungen.
- **Ende:** Ohne Folgeseite wird "Mehr laden" entfernt und das Ende des aktuellen Verlaufs verstaendlich mitgeteilt.
- **Zustaende:** Initiales Laden, leerer Verlauf, initialer Fehler mit erneutem Versuch sowie Fehler beim Nachladen sind erkennbar und assistiv wahrnehmbar. Ein Fehler beim Nachladen behaelt bereits geladene Eintraege.
- **Privacy und Sprache:** Es werden nur die vorhandenen Audit-Felder verwendet. Passwoerter, Tokens, Hashes, Request-Bodies, interne Fehlerdetails und rohe technische IDs erscheinen nicht als sichtbare Daten. Unaufloesbare Referenzen erhalten einen neutralen lesbaren Text.
- **Begrenzung:** Hoechstens 10.000 Events in der aktuellen Runtime. Reset tauscht den Verlauf aus, Prozessende verliert ihn. UI und Dokumentation versprechen keine dauerhafte oder vollstaendige Protokollierung und keine Vorher-/Nachher-Aenderungen.
- **Responsiv/A11y:** Navigation, Ereignisse und Ladeaktion funktionieren per Tastatur und bleiben auf schmalen Viewports/bei 200-%-Zoom verfuegbar. Neue Eintraege werden Assistenztechnik gemeldet, ohne ungefragten Fokuswechsel.
