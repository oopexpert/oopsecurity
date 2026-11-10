# Workflow: stabile Beziehungen-Oberflaeche

## Auftrag und Status
- Auftrag: Beziehungen-Ansicht verfeinern und die zugrunde liegenden UI/UX-Regeln abstrakt im Skill und in den passenden Agentenkonfigurationen verankern.
- Status: aktuelle Erweiterungsrunde abgeschlossen und verifiziert; vorherige Beziehungen-, Admin- und Responsivitaetsanpassungen bleiben erhalten.
- Umfang: Zugriff-Leuchte bei der Abfrage, abhaengige Feldreihenfolge und Enablement, Abstand der SYSTEM-Sidebargruppe sowie zugehoerige abstrakte UI/UX-Regeln.

## Phasen
| Phase | Status | Ergebnis |
| --- | --- | --- |
| Anforderungen und Bestand | abgeschlossen | Neue Kriterien fuer Ergebnis-Leuchte, Abfrage-Feldreihenfolge und Sidebar-Abstand in `acceptance-criteria.md` festgehalten. |
| UI/UX-Standards | abgeschlossen | Regeln zu fluechtigem Ergebnisfeedback, dependent field reveal, eigenen Control-Voraussetzungen und proximaler Gruppierung in lokalen Skills/Agenten erweitert; Farblampe als enge bewusste Ausnahme in `AGENTS.md` festgehalten. |
| Umsetzung | abgeschlossen | Ergebnisleuchte neben Abfrageaktion mit Live-Status, 2-Sekunden-Fade und reduced-motion Verhalten; Query-Felder in Abhaengigkeitsreihenfolge mit feldspezifischem Enablement; SYSTEM-Label spacing korrigiert. Tests erweitert. |
| Verifikation | abgeschlossen | 56 Frontend-Tests, Typecheck, Build und `git diff --check` erfolgreich. |

## Artefakte
- `security/docs/workflow/relationship-stable-layout/acceptance-criteria.md`
- `security/docs/workflow/relationship-stable-layout/orchestration-summary.md`

## Uebergaben
- `@ui-ux-designer`: neue generische Feedback-/Layout-/Gruppierungsregeln in lokalen Skills/Agentenkonfigurationen ergaenzt.
- `@frontend-developer`: Query-Ergebnis und Feldreihenfolge sowie Sidebar-Abstand implementiert und Tests erweitert.

## Checks
- `web-admin/frontend`: `npm test -- --run` — 56 Tests bestanden.
- `web-admin/frontend`: `npm run typecheck` — erfolgreich.
- `web-admin/frontend`: `npm run build` — erfolgreich (Vite Produktionsbuild).
- Monorepo-Root: `git diff --check` — erfolgreich; erwartete LF/CRLF-Hinweise von Git.
- Fuer aktuelle Runde manuell zu pruefen bzw. nicht durch jsdom abgedeckt: echte Browser-Layoutgeometrie, 2-Sekunden-Fade, reduced-motion Darstellung, Screenreader, 200%-Zoom und Kontrast.

## Offene Fragen und Annahmen
- Bewusste Produktentscheidung: die Zugriff-Leuchte ist rot/gruen ohne sichtbaren Text oder Symbol und fadet nach zwei Sekunden aus. Fuer Screenreader bleibt ein textlicher Live-Status erhalten; bei `prefers-reduced-motion` bleibt die Ergebnisfarbe bis zur naechsten Aenderung stehen. Farbunterscheidbarkeit bleibt ein manuell zu pruefender Accessibility-Risikopunkt.
- Vorbestehende Aenderungen in `web-admin/frontend/src/style.css`, `web-admin/frontend/src/web-admin.tsx` und `web-admin/frontend/src/web-admin.test.tsx` wurden vorab gelesen und beibehalten; keine Commits oder Loeschungen ausgefuehrt.
- Browserlayout, reale 2-Sekunden-Wahrnehmung, reduced-motion Darstellung, Screenreader, 200%-Zoom und Kontrast wurden nicht manuell verifiziert.
- `.opencode/` ist lokal ignoriert: Skill-/Agenten-Aenderungen liegen in der Arbeitskopie, werden aber nicht durch Git angezeigt oder versioniert. `AGENTS.md` ist versioniert und enthaelt nun die projektspezifische Lampen-Ausnahme.
