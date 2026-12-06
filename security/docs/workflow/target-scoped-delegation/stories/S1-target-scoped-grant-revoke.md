# S1: Zielbezogenes Vergabe- und Entzugsrecht (Anfrage 5.1)

Bezug: `request.md` Abschnitt 5.1. Gemeinsame Testfigur und Begriffe: siehe `README.md` (Abschnitt "Gemeinsame Testfigur").

## Zweck/Nutzen

Ein Fachverantwortlicher eines Mandanten (Manager auf `Client` C1) kann Rechte auf genau diesem Mandanten vergeben und entziehen, ohne ein Recht auf der Wurzel (`SecuritySystem`) zu benoetigen. Die Rechtepruefung bleibt vollstaendig in der Bibliothek; Anwendungen muessen keine eigene Delegationslogik bauen und keine Wurzelrechte verschenken.

## Story-Text

Als **Anwendungsbetreiber (Konsument der Bibliothek)** moechte ich, dass `grantPermission` und `revokePermission` erlaubt sind, wenn der Akteur `PERMISSION_GRANT` bzw. `PERMISSION_REVOKE` auf dem **Zielobjekt** der Berechtigung besitzt (zusaetzlich zur bisherigen Moeglichkeit "auf der Wurzel"), damit ein Mandanten-Manager seine Mitarbeiter auf seinem Mandanten selbst verwalten kann, ohne andere Mandanten, die Wurzel oder Administratorrechte beeinflussen zu koennen.

## Prioritaet und INVEST

- **Prioritaet: P1 (Muss, Kern).** Ohne S1 entsteht kein Nutzen der Anfrage; alle weiteren Stories bauen darauf auf bzw. praezisieren es.
- Independent: ja, nutzt nur bestehende Use-Case-Methoden. Negotiable: Wahl der Ausnahmeklasse und der Pruefreihenfolge beim Architect. Valuable: Delegation pro Mandant. Estimable: eine Policy-Erweiterung in zwei Methoden. Small: keine neue Persistenz, kein neues Schema. Testable: Matrix aus Akteur x Ziel x Operation.

## Akzeptanzkriterien (Given/When/Then)

Begriffe: Maria = Manager auf C1 (Rolle Manager enthaelt `SECURITY_PERMISSION_GRANT`, `SECURITY_PERMISSION_REVOKE` und alle Einzelrechte von Inspector), kein Wurzelrecht, kein Administrator. Walter = `PERMISSION_GRANT`/`PERMISSION_REVOKE` nur auf der Wurzel, kein Administrator. Admin = Security Administrator. Freigabe fuer Typ `Client`: {Manager, Inspector}. Pruefidee: U = Unit (Policy/Handler), I = Integration (`SecurityIntegrationTest`), PG = PostgreSQL-Integrationstest (lokal).

**Erfolgsfaelle**

- **S1-AC1 Vergabe auf eigenem Ziel (U, I, PG).** Given Maria ist angemeldet und u1 hat kein Recht auf C1. When Maria `grantPermission(u1, Inspector, C1)` ausfuehrt. Then wird die Berechtigung angelegt, die View nennt Benutzer, Inspector und C1, und `hasPermission(u1, Inspector, C1)` liefert `true`.
- **S1-AC2 Entzug auf eigenem Ziel (U, I, PG).** Given u1 hat `Inspector@C1`. When Maria diese Berechtigung per `revokePermission` entzieht. Then ist sie geloescht und `hasPermission(u1, Inspector, C1)` liefert `false`.
- **S1-AC3 Recht ueber Gruppe (U).** Given Maria besitzt `Manager@C1` nur ueber die Mitgliedschaft in einer Gruppe. When sie `Inspector@C1` vergibt. Then ist das erlaubt wie bei direkter Vergabe; die Gruppenzuordnung auf C2 wuerde fuer C2 nichts ermoeglichen (siehe S1-AC5).
- **S1-AC4 Idempotenz (U).** Given u1 hat `Inspector@C1` bereits. When Maria dieselbe Vergabe erneut ausfuehrt. Then wird die bestehende Berechtigung geliefert, es entsteht keine zweite, keine Ausnahme.

**Grenzen: Mandant, Wurzel, Eskalation**

- **S1-AC5 Mandantengrenze Vergabe (U, I, PG).** Given Maria hat Rechte nur auf C1. When sie `Inspector@C2` vergibt. Then `AccessDeniedException` (oder `PrivilegeEscalationException`, Wahl beim Architect, aber stets eine Verweigerung); es entsteht keine Berechtigung auf C2.
- **S1-AC6 Mandantengrenze Entzug (U, I, PG).** Given u2 hat `Inspector@C2`. When Maria diese Berechtigung entziehen will. Then wird verweigert, die Berechtigung besteht unveraendert weiter.
- **S1-AC7 Keine Wirkung auf die Wurzel (U, I).** Given Maria ist wie oben berechtigt. When sie irgendeine Autoritaet mit Ziel Wurzel vergibt oder eine Wurzel-Berechtigung entzieht. Then wird verweigert; es entsteht/verschwindet keine Wurzel-Berechtigung.
- **S1-AC8 Kein Aufstieg zum Administrator (U, I).** Given die Administratorrolle ist fuer den Typ `Client` freigegeben (Worst Case Konfiguration). When Maria sich oder u1 die Administratorrolle auf C1 vergibt. Then `PrivilegeEscalationException`, weil sie die enthaltenen Rechte (u. a. `SECURITY_ADMIN`) auf C1 nicht besitzt (`assertNoEscalation` unveraendert); ist die Rolle nicht freigegeben: `AuthorityNotAllowedForTypeException`. In keinem Fall entsteht die Berechtigung.
- **S1-AC9 Eskalation unveraendert (U).** Given eine Rolle enthaelt ein Einzelrecht, das Maria auf C1 nicht besitzt. When Maria diese Rolle auf C1 vergibt. Then `PrivilegeEscalationException` wie in 1.0.0.
- **S1-AC10 Keine neue Vererbung (U).** Given Maria hat `PERMISSION_GRANT@C1`. When sie Rechte auf einem anderen registrierten Objekt vergibt, das fachlich "zu C1 gehoert" (z. B. ein Pruefobjekt, das nicht C1 selbst ist). Then wird verweigert; das Zielrecht gilt exakt fuer das genannte Zielobjekt.

**Abwaertskompatibilitaet**

- **S1-AC11 Wurzelrecht-Inhaber unveraendert (U, I, PG).** Given Walter. When er `Inspector@C1` und `Inspector@C2` vergibt/entzieht und eine Wurzel-Berechtigung verwaltet (soweit seine Eskalationspruefung es erlaubt). Then gleiche Ergebnisse und gleiche Ausnahmen wie in `security:1.0.0` (Bestandstests bleiben unveraendert gruen).
- **S1-AC12 Administrator unveraendert (U, I).** Given Admin. When beliebige Vergabe/Entzug. Then wie 1.0.0, insbesondere ohne Eskalationspruefung.
- **S1-AC13 Letzter Admin (U, I).** Given Admin-Berechtigung des letzten Administrators. When Walter oder Admin sie entziehen will. Then `LastAdminRightRevokeException` wie 1.0.0; `AdministrationPolicy.assertCanRevoke` wird auch auf dem neuen Entzugspfad ausgefuehrt.
- **S1-AC14 Oeffentliche Signaturen (U).** Then bleiben `SecurityUseCase.grantPermission`, `revokePermission`, `GrantPermissionCommand` und `PermissionView` signaturgleich (keine Komponenten entfernt oder umbenannt).

**Anonym, fehlende Objekte, Informationsabfluss**

- **S1-AC15 Anonymer Aufrufer (U, I).** Given niemand angemeldet. When `grantPermission` oder `revokePermission` mit beliebigem Inhalt (auch mit `null`-Komponenten oder unbekannter ID) aufgerufen wird. Then immer `NotAuthenticatedException`, bevor Command-Inhalte, Benutzer, Autoritaeten, Ziele oder Berechtigungen nachgeschlagen werden (`UseCaseProtectionTest` bleibt gruen). Bei ausstehendem Passwortwechsel `PasswordChangeRequiredException`.
- **S1-AC16 Fehlendes Zielobjekt (U, I).** Given C9 ist nicht registriert. When Walter `Inspector@C9` vergibt. Then `NotFoundException` wie 1.0.0. When Maria das tut. Then `AccessDeniedException` (kein Zielrecht auf ein nicht existierendes Objekt; keine Unterscheidung "existiert nicht" gegenueber "nicht berechtigt").
- **S1-AC17 Fehlende Berechtigung beim Entzug (U, I).** Given eine `PermissionId`, die nicht existiert. When Walter entzieht. Then `NotFoundException` wie 1.0.0. When Maria entzieht. Then `AccessDeniedException` (ein nur zielbezogen berechtigter Aufrufer kann nicht erkennen, ob die ID fremd oder nicht vorhanden ist).
- **S1-AC18 Fehlender Benutzer/Autoritaet (U).** Given Maria ist berechtigt, aber Benutzer oder Autoritaet existieren nicht (oder Autoritaet ist geloescht). When sie vergibt. Then `NotFoundException` wie 1.0.0.
- **S1-AC19 Idempotenz ohne Informationsabfluss (U).** Given u1 hat `Inspector@C2`. When Maria `Inspector@C2` "erneut vergibt". Then `AccessDeniedException` (nicht die bestehende View). Given u1 hat die Rolle X auf C1, die ein Einzelrecht enthaelt, das Maria auf C1 nicht besitzt. When Maria `X@C1` fuer u1 "erneut vergibt". Then `PrivilegeEscalationException` statt der bestehenden View: Bei nur zielbezogen berechtigten Akteuren ueberspringt der "existiert schon"-Zweig die Eskalationspruefung nicht. (Fuer Walter bleibt der 1.0.0-Zweig unveraendert, siehe A2.)

**Audit und Loeschen**

- **S1-AC20 Entscheidungsereignis (U).** Given ein Aufruf. Then erzeugt der Guard genau ein Entscheidungsereignis (`ALLOWED`/`DENIED`) je Aufruf, ohne Passwoerter; fuer Walter bleibt es `ALLOWED` mit Ziel Wurzel wie 1.0.0; fuer Maria `ALLOWED` mit Ziel C1; Details zum Ziel verworfener Aufrufe siehe offene Fragen.
- **S1-AC21 Loeschen entfernt Berechtigungen weiterhin (I, PG).** Given Berechtigungen auf C1 (auch Marias). When C1 ausgetragen oder ein Benutzer geloescht wird. Then werden die betroffenen Berechtigungen wie in 1.0.0 entfernt; danach kann Maria auf C1 nichts mehr vergeben.

**Verhalten InMemory = PostgreSQL**

- **S1-AC22 Paritaet (PG).** Then liefern S1-AC1, AC2, AC5 bis AC8, AC11, AC15 bis AC17 und AC21 mit InMemory und PostgreSQL dieselben Ergebnisse und Ausnahmeklassen.

## Scope IN / OUT

**IN:** Pruefung "Zielrecht ODER Wurzelrecht" in `grantPermission` und `revokePermission`; Behandlung von Zielobjekt/Permission-Aufloesung nach der Authentifizierung; Erhalt aller Eskalations-/Letzter-Admin-Pruefungen; Regressionstests (Loeschen, Anonym, Paritaet).

**OUT:** Obergrenze vergebbarer Autoritaeten (S2); Erfolgsaudit mit Benutzer/Autoritaet/Ziel (S3); zielbezogenes Lesen (S6); Vererbung ueber Objekthierarchien; neue Rollen/Rechte in `SecurityRights`; CLI-/Web-Admin-Anpassungen.

## Abhaengigkeiten, Randbedingungen, offene Fragen

- Abhaengigkeiten: keine. Basis fuer S2 (Obergrenze) und Vorbild fuer S6.
- Randbedingung: Dogfooding. Die Guard-Pruefung bleibt erste Anweisung; sie darf kein Command-Inhalt vor der Authentifizierung verwenden. Beim Entzug ist das Ziel erst aus der Berechtigung bekannt: Der Architect loest den Zielbezug so, dass anonyme Aufrufer vorher scheitern und kein Existenz-Orakel entsteht (S1-AC15, AC17).
- Randbedingung: Eine neue Use-Case-Methode ist nicht noetig; falls der Architect doch eine einfuehrt: `SecurityAction` + `SecurityRights` + Guard + `UseCaseProtectionTest`.
- **Annahme A1:** Die Manager-Rolle enthaelt die Einzelrechte der vergebbaren Rollen (sonst scheitert `assertNoEscalation` korrekt). Das ist Konfiguration der Anwendung, nicht Teil der Bibliothek.
- **Annahme A2:** Der "existiert schon"-Rueckkehrzweig bleibt fuer Wurzelrecht-Inhaber unveraendert (Kompatibilitaet), wird aber fuer nur zielbezogen Berechtigte nicht zum Umgehen der Eskalationspruefung (S1-AC19). Vom PO fuer 1.1.0 entschieden; bitte Architect bestaetigen.
- **Offene Frage Q1 (Architect):** Welches Ziel tragen `DENIED`-Entscheidungsereignisse bei zielbezogenen Aufrufen (Vorschlag: Zielobjekt der Anfrage; 1.0.0-Verhalten: Wurzel)? Auswirkung auf Audit-Auswerter pruefen.
- **Offene Frage Q2 (Architect):** Verhalten bei Gruppen als Ziel (`Group` ist `SecuredObject`): Gilt das Zielrecht auf einer Gruppe wie auf jedem Objekt? Vorschlag: ja, ohne Sonderregel; Eskalationsschutz bei Mitgliedschaften (`assertNoEscalationForMembership`) bleibt unveraendert.

## Hinweise

- **Architektur:** Aenderung in `PermissionAndSecuredObjectHandler`/`AccessGuard` (Pruefung "Ziel oder Wurzel" ohne Audit-Doppelung); Policy-Logik in `domain.service`. Keine neue Vererbung, keine neuen Ports.
- **Sicherheit:** Keine Rechteausweitung (Eskalationspruefung unveraendert und gegen das Zielobjekt), keine Existenz-Orakel fuer fremde Mandanten, Administrator-/Wurzel-Pfade unveraendert, letzter Admin geschuetzt.
- **UX:** entfaellt (reine Bibliothek). Fehlermeldungen der Ausnahmen bleiben deutsch.
- **Release:** Minor (1.1.0), `feat:`; keine Aenderung oeffentlicher Records/Ports.
