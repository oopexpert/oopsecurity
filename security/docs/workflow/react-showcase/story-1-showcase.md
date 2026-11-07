# React-Showcase: Story-Satz

## Zweck und Nutzen

Entwicklerinnen und Entwickler, die `security` evaluieren oder integrieren möchten, sollen die zentralen Bibliothekskonzepte anhand verständlicher Beispiele erkunden können. Das Showcase ist ausschließlich statisch/interaktiv: Es gibt keine HTTP-/API-Verbindung, keine echte Benutzerverwaltung, keine produktive Anmeldung und keine persistenten Änderungen. Alle Beispieldaten sind fiktiv und vorgegeben; simulierte Zustandsänderungen bleiben flüchtig und als Demo erkennbar.

Der Story-Satz setzt den Strategiebrief `strategy.md` um. Story 1 ist die Grundlage; Stories 2–7 können danach in beliebiger Reihenfolge umgesetzt werden.

## Gemeinsame fachliche Randbedingungen

- Ein jederzeit sichtbarer, auch in interaktiven Zuständen vorhandener Demo-Hinweis kennzeichnet Oberfläche und Daten als Simulation. Er darf nicht ausschließlich auf einer Einstiegsseite stehen.
- Es werden keine echten Zugangsdaten, personenbezogenen Daten oder vertraulichen Tokens abgefragt oder verwendet.
- Die Oberfläche behauptet weder eine Verbindung zu einem Backend noch, dass sie Entscheidungen oder Änderungen an der Bibliothek ausführt.
- Interaktive Zustände verwenden nur vorgegebene, flüchtige Beispieldaten und lassen sich auf den Ausgangszustand zurücksetzen. Nach Neuladen gilt wieder der definierte Demo-Ausgangszustand.
- Die Bibliothek unterstützt Benutzer, Gruppen mit verschachtelten Mitgliedschaften, hierarchisch zusammengesetzte Rechte/Rollen, objektbezogene Grants und effektive Berechtigungsprüfungen. Ihr Berechtigungsmodell schützt auch die Verwaltung selbst.
- Login-Brute-force-Schutz ist konto- und nicht IP-basiert: Standard sind fünf Fehlversuche in einem gleitenden 15-Minuten-Fenster und 15 Minuten Sperre; die Werte sind konfigurierbar. Unbekannte Benutzernamen werden nicht gespeichert; unbekannte und gesperrte Konten verwenden einen Dummy-Hash und dieselbe generische Fehlermeldung.
- Der letzte Administrator kann weder gelöscht werden noch sein Admin-Recht verlieren, auch nicht mittelbar durch Gruppen- oder Rollenänderungen.
- Audit-Ereignisse werden persistiert. Erfolgsereignisse einer Fachaenderung werden gemeinsam mit dieser gespeichert; Denials und Fehler werden unabhängig davon persistiert. Audit-Abfragen gehören nicht zur Use-Case-API.
- Die Bibliothek ist kein SSO-Anbieter und stellt keinen verteilten Web-Sessiondienst bereit. Ihre Sitzung gilt je Thread; die einbettende Anwendung verantwortet ihre Web-Authentifizierung und Web-Sitzungen.

---

## Story 1 – Als Demo erkennbaren Showcase-Rahmen bereitstellen

**Story-Text:** Als evaluierende Entwicklerin möchte ich den Simulationscharakter und den Umfang des React-Showcases jederzeit erkennen, damit ich Beispielverhalten nicht mit einer echten Sicherheitsverwaltung verwechsle.

**Zweck/Nutzen:** Schafft einen sicheren, verständlichen Rahmen für alle nachfolgenden Beispiele und verhindert falsche Erwartungen an Backend, Persistenz oder Authentifizierung.

**Priorität:** Muss (P1) – Voraussetzung für sämtliche Showcase-Inhalte.

**INVEST-Begründung:** Wertvoll und testbar als eigenständige Oberfläche; klein genug auf den persistent sichtbaren Hinweis, den statischen Charakter und den Demo-Datenrahmen begrenzt. Die Abhängigkeit der späteren Stories von diesem Rahmen ist fachlich notwendig.

**Akzeptanzkriterien:**

1. **Given** die Showcase-Oberfläche ist geöffnet, **When** eine beliebige Seite oder ein beliebiger Interaktionszustand angezeigt wird, **Then** ist ein klar verständlicher Demo-/Simulationshinweis sichtbar und bleibt auch bei Navigation und Zustandswechseln sichtbar.
2. **Given** eine Person nutzt eine Interaktion des Showcases, **When** sie eine Auswahl trifft oder einen Demo-Ablauf auslöst, **Then** wird klar, dass ausschließlich ein Beispielzustand dargestellt wird und keine Änderung an einem echten Sicherheitssystem erfolgt.
3. **Given** die Person sucht nach einer Backend-Verbindung, **When** sie die Oberfläche betrachtet oder eine Demo-Interaktion ausführt, **Then** wird keine HTTP-/API-Verbindung, echte Anmeldung oder produktive Datenverwaltung behauptet oder angeboten.
4. **Given** ein Demo-Zustand wurde interaktiv verändert, **When** die Person die Demo zurücksetzt oder die Seite neu lädt, **Then** erscheint wieder der dokumentierte Ausgangszustand und es bleibt keine Änderung persistent erhalten.
5. **Given** die Oberfläche zeigt Beispieldaten, **When** diese betrachtet werden, **Then** sind sie erkennbar fiktiv und enthalten keine echten Zugangsdaten, personenbezogenen Daten oder Tokens.

**Scope IN:** Permanenter Demo-Hinweis, statische/offline Einordnung, Kennzeichnung fiktiver Beispieldaten, Reset und nicht-persistenter Simulationszustand.

**Scope OUT:** Aufbau einer HTTP-/API-Anbindung, echte Benutzerverwaltung, Speicherung von Änderungen, produktive Authentifizierung, echte Autorisierungsentscheidungen.

**Abhängigkeiten und Randbedingungen:** Keine; bildet die Voraussetzung für Stories 2–7. Muss auf allen Showcase-Ansichten gelten.

**Annahmen/offene Fragen:** Angenommen wird ein definierter Ausgangsdatensatz, der beim Öffnen und nach Reset gleichermaßen gilt. Keine entscheidende fachliche Unklarheit.

**Architektur-/UX-/Security-Hinweise:** @architect soll die technische Zerlegung des statischen und flüchtigen Demo-Rahmens übernehmen, ohne HTTP/API oder persistente Speicherung einzuführen. UX: Der Hinweis muss lesbar und dauerhaft präsent, aber nicht mit Fachinhalten verwechselbar sein. Security: Keine Formulare, die reale Passwörter oder Tokens anfordern.

---

## Story 2 – Benutzer und verschachtelte Gruppen nachvollziehen

**Story-Text:** Als evaluierende Entwicklerin möchte ich fiktive Benutzer und Gruppen einschließlich verschachtelter Mitgliedschaften erkunden, damit ich die Organisationsstruktur und deren Einfluss auf die Sicherheitsverwaltung nachvollziehen kann.

**Zweck/Nutzen:** Veranschaulicht Benutzer und die Gruppenmitgliedschaft von Benutzern oder anderen Gruppen, statt Gruppen fälschlich als flache Listen darzustellen.

**Priorität:** Muss (P1) – zentrale Bibliotheksfähigkeit und Grundlage für die Berechtigungsbeispiele.

**INVEST-Begründung:** Eigenständig wertvoll, verhandelbar auf das Lesen/Erkunden vorbereiteter Beispiele begrenzt und anhand angezeigter Mitgliedschaftspfade testbar. Keine echte Administration erforderlich.

**Akzeptanzkriterien:**

1. **Given** der fiktive Beispieldatensatz ist geladen, **When** die Person eine Gruppe auswählt, **Then** werden direkte Benutzer-Mitglieder und direkte Gruppen-Mitglieder unterscheidbar dargestellt.
2. **Given** eine Gruppe enthält eine weitere Gruppe, **When** die Person deren Mitgliedschaftspfad erkundet, **Then** wird die Verschachtelung erkennbar angezeigt und kein Gruppenmitglied fälschlich als direkter Benutzer dargestellt.
3. **Given** die Person betrachtet Benutzer- und Gruppendaten, **When** sie durch die Beispieldaten navigiert, **Then** sind alle dargestellten Identitäten fiktiv und die Demo-Kennzeichnung bleibt sichtbar.
4. **Given** die Person versucht über die Ansicht eine Mitgliedschaft zu ändern, **When** sie eine angebotene Demo-Interaktion nutzt, **Then** betrifft diese nur den flüchtigen Beispieldatensatz, ist als Simulation erkennbar und kann zurückgesetzt werden; es wird keine echte Benutzer- oder Gruppenverwaltung ausgeführt.

**Scope IN:** Fiktive Benutzer, Gruppen, direkte und verschachtelte Mitgliedschaften, erkundbare vorbereitete Beispiele.

**Scope OUT:** Benutzer anlegen/ändern/löschen, reale Gruppen verwalten, Änderungen persistieren, administrative Workflows.

**Abhängigkeiten und Randbedingungen:** Story 1. Gruppenmitgliedschaften können Gruppen enthalten; Darstellung muss direkte und über die Verschachtelung erreichbare Beziehungen unterscheidbar halten.

**Annahmen/offene Fragen:** Angenommen wird mindestens ein Beispieldatensatz mit zwei Ebenen verschachtelter Gruppenmitgliedschaft. Eine offene Auswahl der Beispielnamen ist nicht fachlich entscheidend.

**Architektur-/UX-/Security-Hinweise:** @architect soll den fachlichen Datenfluss und die Demo-Zustandsgrenzen zerlegen, nicht konkrete Datenmodelle vorgeben. UX: Verschachtelung und direkte/indirekte Beziehungen verständlich kennzeichnen. Security: Fiktive Namen verwenden; keine echten Benutzerdaten abbilden.

---

## Story 3 – Rechte- und Rollen-Hierarchien erkunden

**Story-Text:** Als evaluierende Entwicklerin möchte ich Rechte und Rollen einschließlich ihrer Hierarchien untersuchen, damit ich verstehe, wie Berechtigungen aus zusammengesetzten Rollen entstehen.

**Zweck/Nutzen:** Macht sichtbar, dass Rollen Rechte und weitere Rollen enthalten können und Berechtigungen nicht nur flache Einzelzuweisungen sind.

**Priorität:** Muss (P1) – Kernkonzept der Bibliothek.

**INVEST-Begründung:** Eigenständig wertvoll und innerhalb eines vorbereiteten Beispiels klein; das angezeigte Hierarchie-Ergebnis ist beobachtbar und testbar. Keine Änderung der Bibliothekslogik.

**Akzeptanzkriterien:**

1. **Given** die Beispieldaten enthalten eine Rolle mit einem Recht und einer weiteren Rolle, **When** die Person die Rollenstruktur erkundet, **Then** werden direkte Rechte und enthaltene Rollen unterscheidbar dargestellt.
2. **Given** die Person wählt ein Recht oder eine Rolle, **When** sie dessen Zugehörigkeit innerhalb der Hierarchie betrachtet, **Then** ist der nachvollziehbare Pfad zu den enthaltenen Rechten bzw. Rollen erkennbar.
3. **Given** die Person löst eine Demo-Änderung an einer Rollenbeispielansicht aus, **When** ein Zustand aktualisiert wird, **Then** wird ausschließlich die simulierte Ansicht verändert, die Wirkung als Demo gekennzeichnet und der Ausgangszustand ist wiederherstellbar.

**Scope IN:** Fiktive Rechte-/Rollen-Beispiele, verschachtelte Rollenkomposition und nachvollziehbare Hierarchiedarstellung.

**Scope OUT:** Echte Rechte oder Rollen definieren, Systemrollen ändern, produktive Vergabe/Entziehung oder persistente Änderungen.

**Abhängigkeiten und Randbedingungen:** Story 1. Die dargestellte Hierarchie muss Rechte und Rollen als unterschiedliche Elemente korrekt ausweisen.

**Annahmen/offene Fragen:** Angenommen wird mindestens ein Beispiel mit einer Rolle, die sowohl ein Recht als auch eine weitere Rolle enthält.

**Architektur-/UX-/Security-Hinweise:** @architect zerlegt die Anzeige des Hierarchiepfads ohne konkrete Datenstruktur festzulegen. UX: Verschachtelung, direkte Einträge und abgeleitete Inhalte müssen ohne Farberkennung allein verständlich sein. Security: Keine Behauptung, dass UI-Auswahl selbst eine Berechtigung erteilt.

---

## Story 4 – Objektbezogene Grants und effektive Berechtigungen verstehen

**Story-Text:** Als evaluierende Entwicklerin möchte ich objektbezogene Grants und eine nachvollziehbare effektive Berechtigungsprüfung anhand von Beispieldaten erkunden, damit ich den Unterschied zwischen direkter Zuweisung und wirksamer Berechtigung verstehe.

**Zweck/Nutzen:** Zeigt, dass Rollen oder Rechte Benutzern oder Gruppen an konkreten geschützten Objekten zugewiesen werden und dass Gruppen- sowie Rollenhierarchien das effektive Ergebnis beeinflussen können.

**Priorität:** Muss (P1) – zentraler fachlicher Wert des Showcase.

**INVEST-Begründung:** Ein kohärenter, unabhängig nutzbarer Erkundungsablauf mit beobachtbarem Prüfergebnis; die fachliche Komplexität ist durch einen begrenzten, vorgegebenen Datensatz eingeschränkt.

**Akzeptanzkriterien:**

1. **Given** Beispieldaten enthalten Grants an einen Benutzer oder eine Gruppe auf einem geschützten Objekt, **When** die Person die Grants erkundet, **Then** werden Subjekt (Benutzer/Gruppe), Recht oder Rolle und konkretes Zielobjekt erkennbar zugeordnet.
2. **Given** einem Benutzer ist ein Recht nicht direkt, aber über eine Gruppenmitgliedschaft und/oder Rollenkomposition erreichbar, **When** die Person die effektive Berechtigung für das Beispielobjekt betrachtet, **Then** zeigt die Demo das wirksame Ergebnis und einen verständlichen Ableitungspfad statt es als direkte Zuweisung auszugeben.
3. **Given** ein Beispiel enthält keinen passenden Grant für das gewählte Subjekt und Objekt, **When** die Person die effektive Berechtigung prüft, **Then** wird ein negatives Ergebnis angezeigt und es wird keine Berechtigung aus einem anderen Zielobjekt abgeleitet.
4. **Given** die Person wechselt in der Simulation Subjekt, Berechtigung oder Zielobjekt, **When** das Ergebnis aktualisiert wird, **Then** ist es ausdrücklich ein Ergebnis der vorbereiteten Demo-Daten und keine reale Autorisierungsentscheidung der Java-Bibliothek.

**Scope IN:** Fiktive zielbezogene Grants, direkte/effektive Ergebnisdarstellung und nachvollziehbare Ableitung über Gruppen- und Rollenhierarchien.

**Scope OUT:** Live-Prüfung durch die Bibliothek, reale Autorisierungsentscheidungen, produktive Grant-Verwaltung oder dauerhafte Änderungen.

**Abhängigkeiten und Randbedingungen:** Stories 1–3. Grants sind objektbezogen; eine Zuweisung auf einem Ziel ist nicht als globale Berechtigung für andere Objekte darzustellen.

**Annahmen/offene Fragen:** Angenommen wird ein Satz von Beispielen mit positivem und negativem Prüfergebnis sowie mindestens einem indirekten Berechtigungspfad.

**Architektur-/UX-/Security-Hinweise:** @architect soll klären, wie die vorbereiteten Demonstrationsfälle abgegrenzt werden, ohne Bibliotheks-API oder Berechnungsimplementierung vorwegzunehmen. UX: Ergebnis, Zielobjekt und Herleitung müssen zusammen sichtbar sein. Security: Ergebnis konsequent als Simulation benennen; keine Integration mit realen Objekten.

---

## Story 5 – Selbstabsicherung und Admin-Schutz erklären

**Story-Text:** Als evaluierende Entwicklerin möchte ich die Selbstabsicherung der Verwaltung und den Schutz des letzten Administrators an Beispielen nachvollziehen, damit ich die sicherheitsrelevanten Grenzen administrativer Änderungen verstehe.

**Zweck/Nutzen:** Vermittelt, dass Verwaltungsaktionen selbst Anmeldung und passende Rechte erfordern und dass der letzte Administrator auch durch indirekte Gruppen- oder Rollenänderungen erhalten bleibt.

**Priorität:** Muss (P1) – Sicherheitsregeln dürfen nicht irreführend vereinfacht werden.

**INVEST-Begründung:** Ein klar abgegrenzter Erklär- und Demo-Ablauf mit beobachtbaren erlaubten/abgelehnten Ergebnissen; wertvoll auch ohne echte Verwaltung.

**Akzeptanzkriterien:**

1. **Given** ein vorbereiteter, nicht angemeldeter Demo-Akteur versucht eine geschützte Verwaltungsaktion, **When** der Szenarioablauf dargestellt wird, **Then** zeigt er die Ablehnung wegen fehlender Anmeldung und nicht eine erfolgreiche Verwaltung.
2. **Given** ein angemeldeter Demo-Akteur besitzt für die gezeigte Verwaltungsaktion kein passendes Recht, **When** der Ablauf diese Aktion darstellt, **Then** wird die Ablehnung wegen fehlender Berechtigung nachvollziehbar gezeigt.
3. **Given** der Beispieldatensatz enthält nur einen Administrator, **When** ein Szenario dessen Löschung oder den Entzug seines Admin-Rechts versucht, auch mittelbar durch Gruppen- oder Rollenänderung, **Then** zeigt die Demo die Ablehnung und erhält den letzten Administrator.
4. **Given** ein Szenario betrifft ein geschütztes Systemobjekt, **When** eine Änderung an einem unveränderlichen Systemobjekt dargestellt wird, **Then** wird diese als abgelehnt/geschützt und nicht als erfolgreiche Änderung gezeigt.
5. **Given** ein Demo-Sicherheitsablauf wird betrachtet, **When** sein Ergebnis erscheint, **Then** bleibt erkennbar, dass kein tatsächlicher Zugriffsschutz oder eine Änderung in der Bibliothek ausgeführt wurde.

**Scope IN:** Erklärte Beispiele für Anmeldung/Rechteprüfung, Selbstabsicherung, geschützte Systemobjekte und Erhalt des letzten Administrators einschließlich indirekter Änderungspfade.

**Scope OUT:** Echte Admin-Konten, echte Authentifizierung/Autorisierung, Ausführung administrativer Operationen, Änderung des Bibliotheksverhaltens.

**Abhängigkeiten und Randbedingungen:** Stories 1–4. Die gezeigte Regel darf nicht auf direkte Löschung oder direkten Entzug verkürzt werden: auch Gruppen-/Rollenänderungen können die letzte Admin-Berechtigung entziehen und müssen geschützt sein.

**Annahmen/offene Fragen:** Angenommen wird ein geführtes Beispielszenario mit mindestens einem abgewiesenen indirekten Änderungspfad.

**Architektur-/UX-/Security-Hinweise:** @architect soll die Simulationsgrenze und Szenariobeschreibung zerlegen. UX: Ablehnungsgrund und unveränderter Zustand sind klar zu kommunizieren, ohne echte Fehlermeldungen vorzutäuschen. Security: Keine schreibbare Admin-Oberfläche und keine realen Identitäten.

---

## Story 6 – Konto-Brute-force-Schutz als Simulation nachvollziehen

**Story-Text:** Als evaluierende Entwicklerin möchte ich den konto-bezogenen Login-Sperrmechanismus anhand eines sicheren Demo-Szenarios nachvollziehen, damit ich Schwellenwert, Zeitfenster und Sperrdauer korrekt verstehe.

**Zweck/Nutzen:** Vermittelt die dokumentierten Standardwerte und Grenzen des Login-Schutzes, ohne eine echte Anmeldung oder Eingabe eines Passworts anzubieten.

**Priorität:** Sollte (P2) – wichtige Sicherheitsfähigkeit, aber nicht Voraussetzung für das Verständnis des Kernmodells.

**INVEST-Begründung:** Unabhängig als begrenzte Simulation testbar; die Geschichte zeigt nur einen vordefinierten Ablauf und benötigt keine Login-Infrastruktur.

**Akzeptanzkriterien:**

1. **Given** das Demo-Szenario verwendet die Standardkonfiguration, **When** die Person wiederholte Fehlversuche auslöst, **Then** zeigt die Simulation fünf Fehlversuche innerhalb eines gleitenden 15-Minuten-Fensters und anschließend eine Kontosperre von 15 Minuten.
2. **Given** das Szenario verwendet andere konfigurierte Schwellen-/Zeitwerte, **When** die Person dieses Szenario auswählt, **Then** macht die Anzeige deutlich, dass die Standardwerte konfigurierbar sind und zeigt die im Szenario benutzten Werte.
3. **Given** das Beispiel betrifft einen unbekannten Benutzernamen oder ein gesperrtes Konto, **When** die Demo die Login-Antwort veranschaulicht, **Then** zeigt sie die gleiche generische Fehlermeldung für beide Fälle und erklärt, dass unbekannte Benutzernamen nicht gespeichert werden.
4. **Given** die Person erkundet den Sperrmechanismus, **When** sie einen Ablauf startet, **Then** werden weder Passwort noch Token abgefragt und keine echte Anmeldung ausgeführt.
5. **Given** der Demo-Fehlversuchszähler wurde verändert, **When** die Person zurücksetzt oder neu lädt, **Then** wird der flüchtige Ausgangszustand wiederhergestellt.

**Scope IN:** Vordefinierte Fehlversuchssimulation, Standardwerte, Konfigurierbarkeit, generische Fehlermeldung und Konto-bezogene Begrenzung.

**Scope OUT:** Reale Login-Formulare oder Kontosperren, IP-basierte Begrenzung, Übermittlung/Verarbeitung von Passwörtern, produktive Authentifizierung.

**Abhängigkeiten und Randbedingungen:** Story 1. Standardwerte müssen exakt als fünf Versuche im gleitenden 15-Minuten-Fenster und 15 Minuten Sperre angegeben werden; Schutz zählt pro Konto, nicht per Client-IP.

**Annahmen/offene Fragen:** Angenommen wird eine ausschließlich mit Demo-Aktionen bedienbare Simulation ohne Passworteingabe.

**Architektur-/UX-/Security-Hinweise:** @architect soll nur die begrenzte Demo-Simulation planen und keine Login-Integration vorsehen. UX: Zeitfenster, Schwelle und Sperrdauer sichtbar auseinanderhalten. Security: Keine Passwortfelder, Tokens oder IP-Sammelung; gleiche generische Antwort nicht durch zusätzliche Kontoinformationen unterlaufen.

---

## Story 7 – Audit- und Integrationsgrenzen korrekt einordnen

**Story-Text:** Als evaluierende Entwicklerin möchte ich Audit-Verhalten und Integrationsgrenzen der Bibliothek erklärt bekommen, damit ich Persistenz, Audit-Abfragen und Web-Authentifizierung nicht als vom Showcase oder Use Case bereitgestellte Funktionen missverstehe.

**Zweck/Nutzen:** Beugt falschen Architektur- und Sicherheitsannahmen vor: Audit wird persistiert, aber Audit-Abfragen sind nicht Teil der Use-Case-API; die Bibliothek ist weder SSO noch verteilter Web-Sessiondienst.

**Priorität:** Muss (P1) – notwendige Produktgrenze zur Vermeidung irreführender Integrationsversprechen.

**INVEST-Begründung:** Eigenständig wertvoll, auf fachliche Erklärungen und illustrative Beispiele begrenzt und durch konkrete Aussagen/Abwesenheit falscher Funktionen testbar.

**Akzeptanzkriterien:**

1. **Given** die Person betrachtet die Audit-Erklärung, **When** Erfolg, Denial oder Fehler beschrieben werden, **Then** ist korrekt dargestellt, dass Audit-Ereignisse persistiert werden, Erfolgsereignisse einer Fachänderung gemeinsam mit ihr gespeichert werden und Denials/Fehler unabhängig persistiert werden.
2. **Given** die Person sucht nach einer Audit-Abfrage im Use-Case-Angebot, **When** die Showcase-Grenzen angezeigt werden, **Then** wird ausdrücklich erklärt, dass Audit-Abfragen nicht Teil der Use-Case-API sind; eine beispielhafte Anzeige wird nicht als Live-Abfrage ausgegeben.
3. **Given** die Person betrachtet die Integrationshinweise, **When** die Grenzen für Web-Anwendungen erklärt werden, **Then** wird klar benannt, dass kein SSO und kein verteilter Web-Sessiondienst bereitgestellt wird und die einbettende Anwendung ihre Web-Authentifizierung/-Sitzungen selbst verantwortet.
4. **Given** die Person sieht einen beispielhaften Audit-Eintrag, **When** dessen Inhalt angezeigt wird, **Then** enthält die Illustration keine Passwörter oder Token-Geheimnisse und wird nicht als persistente Abfrage aus der Bibliothek ausgegeben.
5. **Given** die Person sucht im Showcase nach einer Web-Anmeldung, Audit-Suche oder angebundenen API, **When** sie die vorgesehenen Ansichten und Aktionen erkundet, **Then** existiert keine Funktion, die diese Produktivfähigkeiten suggeriert.

**Scope IN:** Fachliche Erklärung der Audit-Persistenz und Transaktionsunterschiede, Hinweis auf fehlende Audit-Abfrage in der Use-Case-API, Abgrenzung zu SSO/verteilten Web-Sitzungen und Integrationsverantwortung der einbettenden Anwendung.

**Scope OUT:** Audit-Suchoberfläche oder Live-Abfrage, Backend-/HTTP-Integration, SSO, Web-Sessionverwaltung, produktive Login-Oberfläche.

**Abhängigkeiten und Randbedingungen:** Story 1. Falls illustrative Audit-Daten verwendet werden, sind sie fiktiv und sichtbar als Beispiele gekennzeichnet. Die Aussage „Audit persistiert“ darf nicht mit „Audit ist über den Use Case abfragbar“ gleichgesetzt werden.

**Annahmen/offene Fragen:** Angenommen wird, dass diese Grenzen in einer Integrations-/Grenzenansicht mit einem kleinen fiktiven Audit-Beispiel vermittelt werden. Eine echte Audit-Abfrage ist ausdrücklich nicht vorgesehen.

**Architektur-/UX-/Security-Hinweise:** @architect soll die Story ohne neue API- oder Persistenzanforderung zerlegen. UX: Persistenz und Abfragbarkeit als getrennte Aussagen präsentieren. Security: Keine Geheimnisse in Beispielereignissen; nicht den Eindruck erwecken, das Showcase selbst protokolliere echte Aktionen.

---

## Priorisierte Reihenfolge und Übergabe

1. **P1:** Story 1 – Demo-Rahmen.
2. **P1:** Stories 2–5 und 7 – Kernkonzepte, Sicherheitsregeln und Integrationsgrenzen; nach Story 1 untereinander unabhängig.
3. **P2:** Story 6 – Login-Brute-force-Schutz als ergänzendes Sicherheitsbeispiel.

**Übergabe:** @architect: technische Zerlegung aller Stories, Wahrung der No-Backend-/No-Persistenz-Grenzen und Prüfung der fachlichen Darstellung; keine Architektur wird mit diesem Story-Satz vorweggenommen. @agile-manager: Phasenplanung mit Story 1 als Voraussetzung und anschließender Auswahl der unabhängigen P1/P2-Stories.

**Gate-Entscheidung:** Fachliches Story-Gate **pass**: Der Story-Satz bleibt innerhalb des Strategiebriefs und der angefragten statischen/interaktiven Demo-Grenzen. Es gibt keine blockierende fachliche Rückfrage. Freigabe zur technischen Zerlegung durch @architect und Phasensteuerung durch @agile-manager; dies ist keine Freigabe zur Implementierung oder zum Release.
