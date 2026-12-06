# Orchestrierungsprotokoll: Zielobjektbezogene Delegation (security 1.1.0)

Auftrag: Anfrage von CheckIt ausplanen, in der Bibliothek `security/` umsetzen und releasen (Release nur ueber den dokumentierten Release-Please-Ablauf, Commits/Push/Release-Ausloesung nur nach Auftrag; der Nutzer hat "releasen" ausdruecklich beauftragt).

Branch: `feat/target-scoped-delegation` (von `origin/main`).

## Phasen

| Phase | Status | Artefakt |
|---|---|---|
| Strategie | uebersprungen (Anforderung liegt fachlich fertig vor) | - |
| Anforderung | abgeschlossen | `request.md` |
| Stories (@product-owner) | abgeschlossen | `stories/README.md`, `stories/S1..S6` |
| Design (@architect) | abgeschlossen | `technical-design.md` |
| Umsetzung | abgeschlossen (S1-S6) | siehe unten |
| Verifikation | abgeschlossen (inkl. Postgres-Gate) | siehe unten |
| Release | offen | - |

## Entscheidungen des Managers zu den Rueckfragen des Architects

- R-1 (fail-open bei nicht konfigurierter Halterrolle): bleibt, wie in der Anfrage verlangt (abwaertskompatibel); Doku-Hinweis.
- Halter der Obergrenze ist `RoleId` (Design akzeptiert); S2-AC19 entfaellt durch den Typ.
- CLI-Befehl `grantable-authorities` (WP7) wird umgesetzt (klein, macht die Funktion ohne Code nutzbar).
- R-2 (Gruppenmitgliedschaft), R-4 (DENIED-Audit bei Rollback): ausserhalb dieser Lieferung, im Release-Hinweis erwaehnt.
- Fehlende Rueckmeldung zu 5.3: wird als letzte Story im selben Minor-Release geliefert.

## Umsetzungsreihenfolge (keine Parallelisierung, gemeinsame Dateien)

1. S1: WP1, WP2
2. S2: WP3 bis WP7
3. S3: WP8 bis WP10
4. S4 + S5: WP11, WP12
5. S6: WP13

## Umsetzung / Handoffs

- Modellwechsel: `backend-developer` und `frontend-developer` laufen auf `github-copilot/gpt-6-luna` (lokale `.opencode/agents`, nicht versioniert; `temperature` entfernt, da vom Modell nicht unterstuetzt).
- S1 (WP1, WP2): `backend-developer` (Luna) fertiggestellt, nach abgebrochenem Erstlauf Teilstand geprueft. Manager hat den Produktions-Diff (AccessGuard, PermissionAndSecuredObjectHandler) gelesen: konform zum Design. Meldung des Developers: `mvn test` 593 Tests, 0 Failures, 0 Errors, 28 Skipped, BUILD SUCCESS (noch nicht unabhaengig vom Manager wiederholt; folgt in der Abschlussverifikation).
- Hinweis: Postgres-Tests (S2/S3) werden geschrieben, aber nur nach ausdruecklicher Freigabe lokal gegen die Compose-Instanz ausgefuehrt.

## Verifikation

- S2 (WP3-WP7), S3 (WP8-WP10), S4+S5 (WP11, WP12), S6 (WP13): jeweils `backend-developer` (Luna), siehe Handoffs; Teststaende 618, 630, 634, 644 Tests ohne Failures.
- Manager: `mvn clean test` unabhaengig ausgefuehrt: 644 Tests, 0 Failures, 0 Errors, 35 Skipped, BUILD SUCCESS.
- `@clean-code-guardian`-Review (nur lesen): keine kritischen Befunde. Wichtig: (1) Fail-open bei unkonfigurierten verschachtelten Halterrollen (bekannt, Design R-1) -> dokumentiert + Test gepinnt; (2) kein DENIED-Audit bei Eskalation (R-4) -> ausserhalb des Umfangs, Release-Hinweis; (3) Fremdimplementierer-Inkompatibilitaet -> Release-Hinweis, Commit `feat:` (Minor 1.1.0 gemaess Design).
- Bereinigung der Review-Hinweise durch `backend-developer`: `mvn test` 645 Tests, 0 Failures, 0 Errors, 35 Skipped, BUILD SUCCESS.
- `security/AGENTS.md` ergaenzt (Muster zielbezogene Aktionen, Schema-Migrationsregel, AuditEvent).
- `release-notes.md` geschrieben.
- PostgreSQL-18-Gate (mit Freigabe des Nutzers, Testinstanz `security-postgres-test-v18` per Compose gestartet): `mvn --batch-mode --no-transfer-progress clean verify '-Dsecurity.postgres.tests=true' '-Dsecurity.postgres.restore.rehearsal=true'`. Erster Lauf: 1 Fehlschlag (`PostgresRestoreRehearsalTest` erwartete hart Schema-Version 5, korrekt ist 6; Test angepasst). Zweiter Lauf: 645 Tests, 0 Failures, 0 Errors, 0 Skipped, BUILD SUCCESS; PostgresSecurityIntegrationTest 31, PostgresCliProcessIntegrationTest 3, PostgresSecurityStoreTest 3, PostgresRestoreRehearsalTest 1, alle gruen. Testinstanz danach gestoppt (Volume erhalten).

## Offene Fragen

- Freigabe fuer Commit, Push, Pull Request und Release-Ablauf (siehe Abschluss).
