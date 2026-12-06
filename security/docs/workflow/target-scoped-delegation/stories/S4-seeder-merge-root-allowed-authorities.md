# S4: Seeder fuehrt die Wurzel-Freigabe zusammen statt sie zu ueberschreiben (Anfrage, Zusatzpunkt)

Bezug: `request.md` Abschnitt "Vorschlaege", Punkt 5 (erster Teil). Testfigur: `README.md`.

## Zweck/Nutzen

`SecuritySeeder` setzt bei jedem Start die fuer den Wurzeltyp (`SecuritySystem`) freigegebenen Autoritaeten auf genau {Security Administrator} und verwirft damit Freigaben, die eine Anwendung zusaetzlich gesetzt hat (z. B. eine weitere Rolle auf der Wurzel). Nach jedem Neustart muesste die Anwendung ihre Konfiguration erneut setzen; zwischen Start und Neukonfiguration sind Vergaben dieser Rolle auf der Wurzel verweigert.

## Story-Text

Als **Anwendungsbetreiber** moechte ich, dass der Seeder die Wurzel-Freigabe mit dem Administratorrecht **zusammenfuehrt** (Bestand plus Administratorrolle), damit von der Anwendung oder einem Administrator konfigurierte Freigaben auf der Wurzel einen Neustart ueberdauern, ohne dass das Systemminimum (Administrator freigegeben) verloren geht.

## Prioritaet und INVEST

- **Prioritaet: P2 (Soll).** Kein Sicherheitsproblem, aber Betriebsrobustheit bei persistenter Datenhaltung (PostgreSQL); unabhaengig vom Kern.
- Independent: ja (S1 bis S3 nicht noetig). Negotiable: Port-Methode "hinzufuegen" oder Lesen/Vereinigen/Schreiben. Valuable: Konfiguration bleibt erhalten. Estimable: eine Seeder-Zeile plus Tests. Small. Testable: Seeder-Start gegen bestehende Konfiguration, InMemory und PostgreSQL.

## Akzeptanzkriterien (Given/When/Then)

- **S4-AC1 Zusammenfuehren (U, I).** Given die Wurzel-Freigabe enthaelt {Security Administrator, X}. When der Seeder erneut laeuft (Neustart derselben Assembly/Datenbank). Then enthaelt sie weiterhin {Security Administrator, X}.
- **S4-AC2 Administrator wird sichergestellt (U, I).** Given eine leere oder fehlende Wurzel-Freigabe. When der Seeder laeuft. Then ist die Wurzel-Freigabe genau {Security Administrator}; Given eine Freigabe {X} ohne Administrator. Then danach {X, Security Administrator}.
- **S4-AC3 Idempotent (U).** When der Seeder mehrfach nacheinander laeuft. Then bleibt die Freigabe unveraendert; es entstehen keine Duplikate oder Fehler.
- **S4-AC4 Erstinstallation unveraendert (I).** Given eine frische Datenbank. When der Seeder laeuft. Then ist die Wurzel-Freigabe {Security Administrator} wie in 1.0.0; Seed-Admin, System-Rollen und -Rechte unveraendert.
- **S4-AC5 Andere Typen unberuehrt (U).** Then aendert der Seeder keine Freigaben anderer Objekttypen (z. B. `Client`).
- **S4-AC6 Entfernen bleibt moeglich (I).** Given ein Administrator entfernt X ueber `setAllowedAuthorities` (Administrator bleibt enthalten). When die Anwendung neu startet. Then bleibt X entfernt (der Seeder fuegt nur Administrator hinzu, stellt keine fruehere Auswahl wieder her).
- **S4-AC7 Verwaiste Eintraege (U).** Given die Freigabe enthaelt eine inzwischen geloeschte Autoritaet. When der Seeder laeuft. Then wird sie nicht beanstandet und nicht stillschweigend gelesen/ausgewertet (die Lesesicht `getAllowedAuthorities` filtert wie bisher), kein Absturz.
- **S4-AC8 InMemory = PostgreSQL (I, PG).** Then liefern beide Adapter in AC1 bis AC6 dasselbe Ergebnis; nach einem Neustart gegen dieselbe PostgreSQL-Datenbank bleibt X erhalten.
- **S4-AC9 Keine Rechteausweitung (I).** Then fuehrt das Zusammenfuehren nicht zu neuen Berechtigungen; eine zusammengefuehrte Freigabe erlaubt weiterhin nur, was Eskalationspruefung und Rechte zulassen (Maria kann auf der Wurzel auch mit X in der Freigabe nichts vergeben, siehe S1-AC7).
- **S4-AC10 Letzter Admin (I).** Then bleiben Seed-Admin, sein Passwortwechselzwang und `LastAdmin*`-Schutz unveraendert.
- **S4-AC11 Gleichzeitiger Start (PG, optional).** Given zwei Instanzen starten gleichzeitig gegen dieselbe Datenbank. Then geht kein vor- oder nebenher gesetzter Eintrag verloren (soweit vom bestehenden Transaktionsmodell tragbar; sonst als bekannte Grenze dokumentieren).

## Scope IN / OUT

**IN:** Zusammenfuehren der Wurzel-Freigabe im Seeder; ggf. additive Port-Methode; Tests fuer InMemory/PostgreSQL.

**OUT:** Freigaben anderer Typen; Bereinigung geloeschter Autoritaeten; Aenderung des Seed-Admins oder der System-Rollen; Schemaaenderung.

## Abhaengigkeiten, Randbedingungen, offene Fragen

- Abhaengigkeiten: keine.
- Randbedingungen: `AllowedAuthoritiesPort` ist oeffentlicher Port - Erweiterung nur additiv (z. B. `default`-Methode) oder ohne Port-Aenderung (Lesen, Vereinigen, Setzen), damit Fremdimplementierungen nicht brechen; Seeder laeuft bei jedem Start, darf Leistung/Reihenfolge der Systemrechte nicht veraendern.
- **Annahme A1:** Der Seeder entfernt nie Eintraege aus der Wurzel-Freigabe.
- **Q1 (Architect):** Atomaritaet des Lesen-Vereinigen-Schreibens bei parallelem Start (siehe S4-AC11).

## Hinweise

- **Architektur:** Aenderung in `SecuritySeeder` (Zeile `allowedAuthorities.setAllowedAuthorities(rootTarget.typeId(), ...)`), Port nur additiv.
- **Sicherheit:** Administrator bleibt immer freigegeben; Zusammenfuehren darf keine Rechte vergeben.
- **UX:** entfaellt. **Release:** Minor (1.1.0), Verhaltensaenderung im Seeder im Release-Hinweis nennen.
