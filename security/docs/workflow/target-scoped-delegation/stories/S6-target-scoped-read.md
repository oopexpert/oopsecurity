# S6: Zielbezogenes Lesen von Berechtigungen (Anfrage 5.3)

Bezug: `request.md` Abschnitt 5.3. Testfigur: `README.md`.

## Zweck/Nutzen

Ein Manager auf C1 soll sehen koennen, wer welche Autoritaet auf C1 besitzt (z. B. aktuelle Inspektoren), um sinnvoll zu vergeben und zu entziehen, ohne fuer die gesamte Wurzel Leserechte zu erhalten und ohne Berechtigungen anderer Mandanten zu sehen.

## Story-Text

Als **Mandanten-Manager (ueber die Anwendung)** moechte ich, dass `getUsersWithAuthority`, `getPermission` und `getPermissions` Berechtigungen auf einem Zielobjekt liefern, wenn ich `PERMISSION_READ` auf **diesem Zielobjekt** besitze, und Berechtigungen anderer Ziele verborgen bleiben, damit ich meinen Mandanten verwalten kann, ohne Wurzel-Leserechte zu benoetigen.

## Prioritaet und INVEST

- **Prioritaet: P3 (Kann, niedrigste Prioritaet der Lieferung).** CheckIt kann die Verwaltungsansicht zunaechst aus eigenen Daten speisen; Vergabe/Entzug (S1, S2) liefern den Kernnutzen.
- Independent: ja, nutzt dasselbe Muster wie S1; zeitlich nach S1 empfohlen. Negotiable: Verhalten bei Mischfaellen (siehe Annahmen). Valuable: Sichtbarkeit je Mandant. Estimable: drei Lesemethoden. Small genug; die schmale Benutzerauswahl-Abfrage ist ausdruecklich **nicht** enthalten. Testable: Sichtbarkeitsmatrix.

## Akzeptanzkriterien (Given/When/Then)

Begriffe: Maria = Manager@C1 mit `PERMISSION_READ@C1` (Rolle Manager enthaelt es), kein Wurzel-Leserecht. Walter-Lese = `PERMISSION_READ` auf der Wurzel. u1 = `Inspector@C1`, u2 = `Inspector@C2`.

- **S6-AC1 Benutzer je Autoritaet auf eigenem Ziel (U, I, PG).** When Maria `getUsersWithAuthority(Inspector, C1)` aufruft. Then enthaelt das Ergebnis u1 (nur Benutzer-Views, kein Passwort-Hash) und nicht u2.
- **S6-AC2 Ziel ohne Leserecht (U, I, PG).** When Maria `getUsersWithAuthority(Inspector, C2)` aufruft. Then `AccessDeniedException`; es werden keine Benutzer geliefert.
- **S6-AC3 Einzelne Berechtigung (U, I).** When Maria `getPermission(u1, Inspector, C1)` aufruft. Then liefert sie die Berechtigung; fuer `getPermission(u2, Inspector, C2)` `AccessDeniedException`.
- **S6-AC4 Berechtigungen eines Subjekts gefiltert (U, I, PG).** Given u1 hat `Inspector@C1` und `Inspector@C2`. When Maria `getPermissions(u1)` aufruft. Then enthaelt das Ergebnis nur die Berechtigung auf C1 (Berechtigungen anderer Ziele und der Wurzel bleiben verborgen); die Liste ist leer, wenn u1 auf C1 nichts hat (nicht eine Ausnahme).
- **S6-AC5 Kein Leserecht irgendwo (U, I).** Given ein Akteur ohne `PERMISSION_READ` auf Wurzel und ohne `PERMISSION_READ` auf irgendeinem Ziel. When er die drei Methoden aufruft (fremde Subjekte bzw. beliebiges Ziel). Then `AccessDeniedException` wie in 1.0.0, nicht eine leere Liste.
- **S6-AC6 Wurzel-Leserecht unveraendert (U, I, PG).** Given Walter-Lese. When er die Methoden aufruft. Then ungefilterte Ergebnisse wie in 1.0.0 (alle Ziele sichtbar).
- **S6-AC7 Administrator unveraendert (U, I).** Given Admin. Then wie 1.0.0.
- **S6-AC8 Eigenes Subjekt unveraendert (U, I).** Given ein Benutzer ohne Leserechte. When er `getPermissions` fuer sich selbst abruft. Then wie 1.0.0 (eigene Berechtigungen vollstaendig, ohne Filter durch Zielrechte).
- **S6-AC9 Mandantengrenze bei Gruppen und Vererbung (U).** Given Maria hat das Leserecht auf C1 ueber eine Gruppenmitgliedschaft. Then gilt es wie bei direkter Vergabe fuer C1 und fuer kein anderes Ziel; `getUsersWithAuthority(Inspector, C1)` bezieht Benutzer, die die Autoritaet ueber Gruppen/Rollen auf C1 haben, wie in 1.0.0 ein.
- **S6-AC10 Fehlende Objekte (U, I).** Given ein nicht registriertes Ziel oder nicht existierende Autoritaet/Subjekt. When Walter-Lese ruft. Then Verhalten wie 1.0.0 (leeres Ergebnis bzw. `NotFoundException`). When Maria ruft. Then `AccessDeniedException` fuer ein Ziel ohne Leserecht, `NotFoundException` nur fuer fehlende Autoritaet bei vorhandenem Leserecht auf dem Ziel; keine Auskunft, ob ein fremdes Ziel existiert.
- **S6-AC11 Anonym (U, I).** Given niemand angemeldet. When eine der drei Methoden aufgerufen wird (auch mit `null`-Komponenten). Then `NotAuthenticatedException` vor jeder Suche; bei offenem Passwortwechsel `PasswordChangeRequiredException`.
- **S6-AC12 Keine Folgenabfrage-Leaks (U).** Then liefern die gefilterten Ergebnisse keine Informationen ueber Berechtigungen auf anderen Zielen (weder Anzahl noch Existenz); Reihenfolge und Format der Views bleiben wie bisher.
- **S6-AC13 Nicht erweitert (U).** Then bleiben `getEffectivePermissions`, `hasPermission` und `getPermittedSecuredObjects` in ihrem 1.0.0-Verhalten (Leserecht nur ueber Wurzel bzw. eigenes Subjekt); eine eigene "schmale Benutzerabfrage fuer die Auswahl" wird nicht eingefuehrt.
- **S6-AC14 InMemory = PostgreSQL (PG).** Then liefern beide Adapter fuer AC1 bis AC6 dieselben Ergebnisse.
- **S6-AC15 Loeschen (I).** Given C1 wird ausgetragen oder u1 geloescht. Then sind die betroffenen Berechtigungen nicht mehr lesbar und Maria verliert mit C1 das Leserecht auf C1 (wie bisher werden Berechtigungen auf C1 entfernt).

## Scope IN / OUT

**IN:** Zielbezogener Lesezugriff fuer `getUsersWithAuthority`, `getPermission(s)`; Filterung auf Ziele mit Leserecht; Regressionsschutz Wurzel/Admin/eigenes Subjekt/Anonym.

**OUT:** Schmale Benutzerabfrage fuer die Auswahl (ausdruecklich nicht Teil der Lieferung; CheckIt stellt die Benutzerliste selbst); `getEffectivePermissions`, `hasPermission`, `getPermittedSecuredObjects`; Lesen von Benutzern, Rollen, Gruppen ausserhalb der Berechtigungsabfragen; Audit fuer Lesezugriffe.

## Abhaengigkeiten, Randbedingungen, offene Fragen

- Abhaengigkeit: weich auf **S1** (gleiches "Ziel oder Wurzel"-Muster im Guard); technisch unabhaengig, Reihenfolge nach S1 empfohlen.
- Randbedingungen: Dogfooding (Guard bzw. gefilterte Lesezugriffe ueber `AccessGuard`, nicht ueber Handler-eigene Sonderpfade); `getUsersWithAuthority` liefert nur `UserView` (kein Hash); keine neue Use-Case-Methode noetig (falls doch: `SecurityAction` + Guard + `UseCaseProtectionTest`).
- **Annahme A1:** `getPermissions(subject)` fuer fremde Subjekte liefert fuer Akteure ohne Wurzel-Leserecht eine auf Ziele mit eigenem Leserecht gefilterte Liste; hat der Akteur nirgends ein Leserecht, `AccessDeniedException` (S6-AC5).
- **Annahme A2:** Das Leserecht gilt exakt je Zielobjekt (keine Vererbung).
- **Q1 (Architect):** Wie wird "Leserecht irgendwo" effizient und ohne Existenzabfluss ermittelt (Zielmenge aus Berechtigungen des Akteurs)?
- **Q2 (Security):** `getPermissions(subject)` fuer einen nicht existierenden Benutzer: `NotFoundException` kann Existenz von Benutzer-IDs verraten, wenn der Akteur nur zielbezogen lesen darf. Vorschlag: bei zielbezogen berechtigten Akteuren wie "kein Treffer" (leere Liste) behandeln - zu entscheiden.

## Hinweise

- **Architektur:** Filter in `PermissionAndSecuredObjectHandler.requireReadAccessTo`/`getUsersWithAuthority`; wiederverwendbare Pruefung "Recht auf Ziel oder Wurzel" aus S1.
- **Sicherheit:** Mandantentrennung beim Lesen; keine Rueckschluesse auf fremde Ziele; kein Passwort-Hash.
- **UX:** entfaellt. **Release:** Minor (1.1.0).
