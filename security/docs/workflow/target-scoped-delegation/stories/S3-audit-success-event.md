# S3: Audit-Erfolgsereignis fuer Vergabe und Entzug mit Benutzer, Autoritaet und Ziel (Anfrage 5.4)

Bezug: `request.md` Abschnitt 5.4. Testfigur: `README.md`.

## Zweck/Nutzen

Bei delegierter Vergabe muss nachvollziehbar sein, **wer wem welche Autoritaet auf welchem Zielobjekt** gegeben oder genommen hat. Heute protokolliert die Bibliothek nur die Guard-Entscheidung (`ALLOWED`/`DENIED`, Ziel = Wurzel), aber kein Erfolgsereignis der Mutation.

## Story-Text

Als **Betreiber/Auditor einer Anwendung** moechte ich, dass jede erfolgreiche Vergabe und jeder erfolgreiche Entzug einer Berechtigung ein Erfolgsereignis mit Akteur, betroffenem Benutzer bzw. Subjekt, Autoritaet und Zielobjekt erzeugt, damit Rechteaenderungen revisionsfaehig nachvollziehbar sind - unabhaengig davon, ob der Akteur ueber Wurzel-, Ziel- oder Administratorrecht handelte.

## Prioritaet und INVEST

- **Prioritaet: P2 (Soll).** Wichtig fuer Nachvollziehbarkeit der Delegation, aber S1/S2 sind ohne S3 sicher nutzbar.
- Independent: technisch unabhaengig von S1/S2 (Erfolgsereignis auch fuer Wurzelrecht-Inhaber), teilt jedoch ggf. Schema-Version 6 mit S2. Negotiable: Darstellung der Zusatzinformation (neues Feld, strukturierter Text, Spalte). Valuable: Revision. Estimable: ein Ereignis je Mutation plus Persistenz. Small. Testable: Ereignisse in InMemory-Store und PostgreSQL pruefbar.

## Akzeptanzkriterien (Given/When/Then)

Ein "Erfolgsereignis" ist ein `AuditEvent` mit `Outcome.SUCCESS`, Aktion `PERMISSION_GRANT` bzw. `PERMISSION_REVOKE`, dem Akteursnamen als `principal` und zusaetzlich den Angaben zu Subjekt, Autoritaet und Ziel (Namen/Kennungen, keine Passwoerter oder Hashes).

- **S3-AC1 Vergabe (U, I, PG).** Given Maria (zielbezogen berechtigt). When sie `Inspector@C1` fuer u1 vergibt. Then wird genau ein Erfolgsereignis veroeffentlicht und persistiert, das Akteur Maria, Benutzer u1, Autoritaet Inspector und Ziel C1 (Typ und Kennung wie bei anderen Ereignissen) eindeutig enthaelt.
- **S3-AC2 Entzug (U, I, PG).** Given u1 hat `Inspector@C1`. When Maria entzieht. Then genau ein Erfolgsereignis `PERMISSION_REVOKE` mit denselben Angaben; die Angaben stammen aus der Berechtigung vor dem Loeschen (auch wenn der Benutzer spaeter geloescht wird, bleibt das Ereignis lesbar).
- **S3-AC3 Alle Autorisierungswege (U).** Given Walter (Wurzelrecht) oder Admin statt Maria. When sie vergeben/entziehen. Then dasselbe Erfolgsereignis mit ihrem Namen als Akteur.
- **S3-AC4 Idempotenz erzeugt kein Erfolgsereignis (U).** Given die Berechtigung existiert bereits. When erneut vergeben wird. Then kein weiteres Erfolgsereignis (keine Mutation), die Guard-Entscheidung wird wie bisher protokolliert.
- **S3-AC5 Fehlschlaege erzeugen kein Erfolgsereignis (U, I, PG).** Given Vergabe/Entzug scheitert (Mandantengrenze, Eskalation, Obergrenze, `NotFoundException`, `LastAdminRightRevokeException`). Then wird kein Erfolgsereignis geschrieben; die Verweigerung bleibt als `DENIED` bzw. Ausnahme nachvollziehbar wie bisher, und bei einem Rollback bleibt nichts Halbes in der Persistenz.
- **S3-AC6 Anonym (U).** Given niemand angemeldet. When Vergabe/Entzug. Then kein Erfolgsereignis, nur wie bisher `DENIED` ohne Principal.
- **S3-AC7 Keine sensiblen Daten (U).** Then enthaelt kein Ereignis Passwoerter, Hashes oder Tokens.
- **S3-AC8 Abwaertskompatibilitaet Audit (U, PG).** Then bleiben `AuditEvent` (Konstruktor mit fuenf Komponenten, Zugriffsmethoden, `Outcome`), `AuditPort`, `AuditEventListener` fuer bestehende Ereignisse unveraendert nutzbar; Ereignisse anderer Aktionen sind inhaltlich unveraendert; Bestands-Auditzeilen aus Schema 5 bleiben lesbar und unveraendert.
- **S3-AC9 Persistenz (PG).** Given neue Version auf migrierter Version-5-Datenbank (Schema 6, siehe S2-AC24). When Maria vergibt. Then ist das Ereignis mit allen Angaben in `sec_audit_events` (bzw. dem vom Architect gewaehlten Ablageort) gespeichert und nach Neustart vorhanden.
- **S3-AC10 InMemory = PostgreSQL (I, PG).** Then liefern beide Adapter fuer AC1 bis AC6 inhaltlich gleiche Ereignisse (Reihenfolge Guard-Entscheidung vor Erfolgsereignis, gleiche Felder).
- **S3-AC11 Log-Adapter (U).** Given `SystemLoggerAudit`. When ein Erfolgsereignis veroeffentlicht wird. Then ist die Zusatzinformation im Log enthalten oder sinnvoll dargestellt (keine Information geht verloren, kein Absturz bei fehlender Zusatzinformation).

## Scope IN / OUT

**IN:** Erfolgsereignis fuer `grantPermission` und `revokePermission` inkl. Zusatzinformation (Subjekt, Autoritaet, Ziel); Persistenz in beiden Adaptern; Log-Darstellung; falls Schemaaenderung noetig, Aufnahme in Migration Version 6.

**OUT:** Erfolgsereignisse fuer weitere Aktionen (Gruppenmitgliedschaft, Rollenaenderung etc.); Audit-Leseschnittstelle/Abfrage-API; Aufbewahrungsfristen; Aenderung der Guard-Ereignisse.

## Abhaengigkeiten, Randbedingungen, offene Fragen

- Abhaengigkeit: keine harte; **weich auf S2** wegen gemeinsamer Schema-Version 6 (Reihenfolge S2 vor S3 bzw. gemeinsame Migration). Wenn der Architect die Zusatzinformation ohne Schemaaenderung abbildet (z. B. strukturierter Text in `target`/`action`), entfaellt die Abhaengigkeit.
- Randbedingungen: `AuditEvent` ist oeffentlicher Record - bestehender 5-Komponenten-Konstruktor und Komponentenreihenfolge muessen funktionsfaehig bleiben; Passwoerter nie ins Audit; Erfolgsereignis nur nach erfolgreicher Mutation (transaktional konsistent).
- **Annahme A1:** Pro Mutation genau ein Erfolgsereignis; Erfolgsereignisse folgen dem Guard-Ereignis desselben Aufrufs.
- **Annahme A2:** Namen (nicht IDs) sind lesbar; zusaetzlich duerfen technische Kennungen fuer Revision enthalten sein (Bibliothek-Audit, keine UI).
- **Q1 (Architect):** Wie wird die Zusatzinformation modelliert (neue Record-Komponente mit Zusatzkonstruktor, Detailfeld, strukturierter String)? Auswirkung auf `AuditEventListener`-Implementierungen von Konsumenten (Web-Admin pinnt 1.0.0) pruefen.
- **Q2 (PO/Architect):** Soll beim Entzug einer Berechtigung, die durch Loeschen von Benutzer/Mandant/Rolle entsteht (Kaskade), ein Ereignis entstehen? PO-Vorschlag: nein (nicht Teil dieser Lieferung).

## Hinweise

- **Architektur:** Ereignis im Handler nach erfolgreicher Mutation veroeffentlichen (wie `auditMutation`); Persistenzadapter und Listener anpassen; Migration gemeinsam mit S2.
- **Sicherheit:** keine Klartextgeheimnisse; Ereignisse nicht durch Akteur manipulierbar; Fehlschlaege duerfen keinen Erfolg vortaeuschen.
- **UX:** entfaellt. **Release:** Minor (1.1.0).
