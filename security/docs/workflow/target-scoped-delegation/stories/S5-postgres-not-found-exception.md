# S5: PostgreSQL wirft bei fehlendem Geschaeftsobjekt dieselbe fachliche Ausnahme wie InMemory (Anfrage, Zusatzpunkt)

Bezug: `request.md` Abschnitt "Vorschlaege", Punkt 5 (zweiter Teil). Testfigur: `README.md`.

## Zweck/Nutzen

Wird ein Geschaeftsobjekt registriert, das die Anwendung nicht aufloesen kann, wirft InMemory die fachliche `NotFoundException` (`SecuredObjectResolverRouter`), PostgreSQL aber `IllegalArgumentException("Business object is not available: ...")`. Konsumenten, die fachliche Fehler (`SecurityDomainException`) behandeln, muessten je Persistenz unterschiedlich fangen; der Persistenz-Adapter verletzt damit die Regel "Fachliche Fehler sind `SecurityDomainException`".

## Story-Text

Als **Entwickler einer Anwendung (Konsument)** moechte ich, dass `registerSecuredObject` bei einem nicht aufloesbaren Geschaeftsobjekt unabhaengig von der Persistenz dieselbe fachliche `NotFoundException` wirft, damit meine Fehlerbehandlung nicht vom verwendeten Adapter abhaengt.

## Prioritaet und INVEST

- **Prioritaet: P3 (Kann/Soll, Konsistenzfehler).** Kleine, isolierte Korrektur; kein Sicherheitsrisiko.
- Independent: ja. Negotiable: Meldungstext (deutsch) und genaue Ausnahmedetails. Valuable: gleichartiges Verhalten. Estimable: eine Stelle im Postgres-Adapter plus Tests. Small. Testable: Paritaetstest InMemory/PostgreSQL.

## Akzeptanzkriterien (Given/When/Then)

- **S5-AC1 Gleiche Ausnahme (U, I, PG).** Given ein `SecuredObject` eines Typs, den der Resolver nicht aufloesen kann (Typ nicht verdrahtet oder Objekt existiert nicht). When `registerSecuredObject` ausgefuehrt wird. Then wirft InMemory und PostgreSQL dieselbe Ausnahmeklasse `NotFoundException` mit denselben fachlichen Angaben (Ressource "BusinessObject", Kennung des Objekts).
- **S5-AC2 Keine Teilzustaende (PG).** Given obiges Szenario. Then entsteht in PostgreSQL kein Eintrag (weder registriertes Ziel noch Berechtigungen/Audit-Erfolg), und der Aufruf laesst die Datenbank konsistent; ein zweiter Aufruf nach Bereitstellung des Objekts gelingt.
- **S5-AC3 Erfolgsfall unveraendert (I, PG).** Given ein aufloesbares Geschaeftsobjekt. When registriert. Then Erfolg wie bisher; doppelte Registrierung weiterhin `SecuredObjectAlreadyRegisteredException`; `SecuritySystem` und `Group` weiterhin ohne Geschaeftsobjektpruefung registrierbar.
- **S5-AC4 Anonym und Rechte (I).** Given niemand angemeldet oder fehlendes Recht. When `registerSecuredObject` mit nicht aufloesbarem Objekt. Then `NotAuthenticatedException` bzw. `AccessDeniedException` (Guard vor Aufloesung; keine Existenzauskunft ueber Geschaeftsobjekte an Unberechtigte).
- **S5-AC5 Keine weiteren IllegalArgument-Pfade bei dieser Fehlersituation (U, PG).** Then taucht "Business object is not available" nicht mehr als `IllegalArgumentException` auf; es gibt keinen anderen Pfad im Postgres-Adapter, der dieselbe Situation anders meldet (Suche im Adapter).
- **S5-AC6 Meldung (U, PG).** Then enthaelt die Meldung der Ausnahme keine SQL- oder Stacktrace-Inhalte.
- **S5-AC7 Dokumentierte Verhaltensaenderung (Doku).** Then wird im Release-Hinweis genannt, dass Postgres-Konsumenten, die `IllegalArgumentException` gefangen haben, nun `NotFoundException` (`SecurityDomainException`) erhalten.

## Scope IN / OUT

**IN:** Ausnahmeklasse und -inhalt im Postgres-Adapter bei fehlendem Geschaeftsobjekt; Paritaetstest; Release-Hinweis.

**OUT:** Weitere Vereinheitlichung der Fehlerbehandlung; Aufloese-Logik des `SecuredObjectResolverRouter`; Schemaaenderung; andere Adapterfehler (SQL-Fehler bleiben `IllegalStateException` o. ae.).

## Abhaengigkeiten, Randbedingungen, offene Fragen

- Abhaengigkeiten: keine.
- Randbedingungen: Fachliche Fehler sind `SecurityDomainException`; Meldungen deutsch, Bezeichner Englisch.
- **Annahme A1:** Die Aenderung zaehlt als Fehlerbehebung und rechtfertigt keinen Major-Sprung; Hinweis im Release-Text.
- **Q1 (Architect):** Gibt es einen Adapterpfad, in dem die Registrierung bereits im Handler ueber den Resolver fehlschlaegt (dann reicht die Pruefung im Adapter nur als Absicherung)?

## Hinweise

- **Architektur:** Aenderung in `PostgresSecurityStore.register(...)`; `NotFoundException` liegt in `domain.model.exception`, Import aus Adapter erlaubt (Abhaengigkeit nach innen).
- **Sicherheit:** keine Detailauskunft ueber interne Zustaende an Anonyme (Guard zuerst).
- **UX:** entfaellt. **Release:** Minor (1.1.0).
