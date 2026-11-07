import { useState } from 'react'
import { demoGroups, demoUsers, navigation, permissionExamples, type PageId } from '../data/demoData'

const pageDescriptions: Record<PageId, { eyebrow: string; title: string; description: string }> = {
  overview: { eyebrow: 'SECURITY · INTERAKTIVES SHOWCASE', title: 'Sicherheit, die sich erklären lässt.', description: 'Entdecke, wie Benutzer, Gruppen, Rollen und objektbezogene Rechte zusammenspielen – anhand kleiner, vollständig fiktiver Beispiele.' },
  groups: { eyebrow: 'IDENTITÄTEN & STRUKTUR', title: 'Zusammenarbeit ist verschachtelt.', description: 'Gruppen können Menschen und weitere Gruppen enthalten. Folge den direkten Mitgliedschaften, ohne indirekte Beziehungen zu verwechseln.' },
  roles: { eyebrow: 'RECHTE & ROLLEN', title: 'Berechtigungen bauen aufeinander auf.', description: 'Eine Rolle kann einzelne Rechte und weitere Rollen enthalten. So werden Zusammensetzungen lesbar statt zu einer flachen Liste.' },
  permissions: { eyebrow: 'ZIELBEZOGENE GRANTS', title: 'Ein Recht gilt nicht überall.', description: 'Erkunde vorbereitete Beispiele für direkte und abgeleitete Berechtigungen – immer im Kontext eines konkreten geschützten Objekts.' },
  protection: { eyebrow: 'SICHERHEITSMODELL', title: 'Auch die Verwaltung ist geschützt.', description: 'Verwaltungsaktionen benötigen selbst Anmeldung und passende Rechte. Systemobjekte und der letzte Administrator bleiben geschützt.' },
  login: { eyebrow: 'KONTO-SCHUTZ', title: 'Fehlversuche bleiben nicht folgenlos.', description: 'Ein passwortfreies, vorberechnetes Szenario macht die konfigurierbare Kontosperre verständlich.' },
  boundaries: { eyebrow: 'VERANTWORTUNG & GRENZEN', title: 'Eine Bibliothek ist kein Web-Backend.', description: 'Audit-Persistenz, Abfragbarkeit und die Aufgaben einer einbettenden Web-Anwendung sind unterschiedliche Dinge.' },
}

function App() {
  const [page, setPage] = useState<PageId>('overview')
  const [selectedGroup, setSelectedGroup] = useState('g-product')
  const [extraMember, setExtraMember] = useState(false)
  const [roleExpanded, setRoleExpanded] = useState(true)
  const [permissionId, setPermissionId] = useState<(typeof permissionExamples)[number]['id']>('inherited')
  const [protectionCase, setProtectionCase] = useState('indirect')
  const [attempts, setAttempts] = useState(0)
  const [lockoutMode, setLockoutMode] = useState<'standard' | 'custom'>('standard')

  const resetDemo = () => {
    setPage('overview')
    setSelectedGroup('g-product')
    setExtraMember(false)
    setRoleExpanded(true)
    setPermissionId('inherited')
    setProtectionCase('indirect')
    setAttempts(0)
    setLockoutMode('standard')
  }

  const activePage = navigation.find((item) => item.id === page)!
  const content = pageDescriptions[page]

  return (
    <div className="app-shell">
      <aside className="sidebar" aria-label="Hauptnavigation">
        <a className="brand" href="#start" onClick={(event) => { event.preventDefault(); setPage('overview') }} aria-label="Security Showcase – Startseite">
          <span className="brand-mark" aria-hidden="true">s.</span>
          <span><strong>security</strong><small>JAVA LIBRARY</small></span>
        </a>
        <div className="sidebar-label">ERKUNDEN</div>
        <nav className="side-nav" aria-label="Showcase-Bereiche">
          {navigation.map((item, index) => (
            <button key={item.id} className={`nav-item ${page === item.id ? 'active' : ''}`} onClick={() => setPage(item.id)} aria-current={page === item.id ? 'page' : undefined}>
              <span className="nav-icon" aria-hidden="true">{item.icon}</span><span>{item.label}</span>
              {index === 0 && <span className="nav-shortcut">⌂</span>}
            </button>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="offline-indicator"><span className="status-dot" /> Lokal &amp; statisch</div>
          <p>Ein Lernbeispiel der Java-Bibliothek. Ohne Verbindung, ohne echte Daten.</p>
          <span className="version-label">SHOWCASE · V 1.0</span>
        </div>
      </aside>

      <main className="main-area" id="start">
        <div className="demo-banner" role="note">
          <span className="banner-icon" aria-hidden="true">✳</span>
          <span><strong>Du bist in einer Demo.</strong> Alles hier ist fiktiv und bleibt nur in diesem Browserzustand.</span>
          <span className="banner-separator" aria-hidden="true">·</span>
          <span className="banner-no-backend">Keine Anmeldung oder Backend-Verbindung</span>
          <button className="reset-button" onClick={resetDemo}><span aria-hidden="true">↺</span> Demo zurücksetzen</button>
        </div>

        <header className="topbar">
          <div className="breadcrumb"><span>Showcase</span><span aria-hidden="true">/</span><strong>{activePage.label}</strong></div>
          <div className="topbar-meta"><span className="fixture-chip"><span aria-hidden="true">✳</span> Fiktive Beispieldaten</span><span className="avatar" aria-label="Demo-Modus">D</span></div>
        </header>

        <div className="page-content">
          <div className="page-heading">
            <div className="eyebrow"><span className="eyebrow-line" />{content.eyebrow}</div>
            <h1>{content.title}</h1>
            <p className="page-description">{content.description}</p>
          </div>
          {page === 'overview' && <Overview setPage={setPage} />}
          {page === 'groups' && <Groups selectedGroup={selectedGroup} setSelectedGroup={setSelectedGroup} extraMember={extraMember} setExtraMember={setExtraMember} />}
          {page === 'roles' && <Roles expanded={roleExpanded} setExpanded={setRoleExpanded} />}
          {page === 'permissions' && <Permissions permissionId={permissionId} setPermissionId={setPermissionId} />}
          {page === 'protection' && <Protection protectionCase={protectionCase} setProtectionCase={setProtectionCase} />}
          {page === 'login' && <LoginProtection attempts={attempts} setAttempts={setAttempts} mode={lockoutMode} setMode={setLockoutMode} />}
          {page === 'boundaries' && <Boundaries />}
          <footer className="page-footer"><span>security · Java-Bibliothek für Rechteverwaltung</span><span>Ein Beispiel. Keine echte Sicherheitsentscheidung.</span></footer>
        </div>
      </main>
    </div>
  )
}

function Overview({ setPage }: { setPage: (page: PageId) => void }) {
  return <>
    <section className="hero-panel">
      <div className="hero-copy"><span className="hero-kicker">EIN MODELL. VIELE ZUSAMMENSPIELE.</span><h2>Von der Identität bis zum geschützten Objekt.</h2><p>Erkunde die Bausteine eines Berechtigungsmodells und sieh, wie ihre Beziehungen in vorbereiteten Beispielen zusammenfinden.</p><button className="primary-button" onClick={() => setPage('permissions')}>Berechtigungen erkunden <span aria-hidden="true">→</span></button></div>
      <div className="hero-illustration" aria-label="Abstrakte Illustration verschachtelter Berechtigungen" role="img"><span className="orbit orbit-one"/><span className="orbit orbit-two"/><span className="orbit orbit-three"/><span className="orbit-core">s</span><span className="orbit-node node-a">U</span><span className="orbit-node node-b">G</span><span className="orbit-node node-c">R</span><span className="orbit-node node-d">✓</span></div>
      <span className="hero-number">01 <span>/ 07</span></span>
    </section>
    <div className="section-title-row"><div><span className="section-eyebrow">DAS MODELL AUF EINEN BLICK</span><h2>Ein gutes Recht hat immer Kontext.</h2></div><span className="section-note">Fiktive Struktur · nur zur Veranschaulichung</span></div>
    <section className="concept-grid" aria-label="Konzepte im Showcase">
      <ConceptCard number="01" title="Benutzer & Gruppen" tag="IDENTITÄT" text="Mitgliedschaften können sich über verschachtelte Gruppen fortsetzen." icon="◎" onClick={() => setPage('groups')} />
      <ConceptCard number="02" title="Rechte & Rollen" tag="HIERARCHIE" text="Rollen bündeln Rechte und weitere Rollen zu nachvollziehbaren Pfaden." icon="◇" onClick={() => setPage('roles')} />
      <ConceptCard number="03" title="Objektbezogene Grants" tag="ZIELKONTEXT" text="Berechtigungen gelten für ein konkretes geschütztes Objekt." icon="⌁" onClick={() => setPage('permissions')} />
    </section>
    <section className="principle-strip"><div className="principle-icon" aria-hidden="true">⌘</div><div><strong>Die Sicherheitsregeln leben in der Java-Bibliothek.</strong><p>Dieses Showcase erklärt Konzepte. Es ruft die Bibliothek nicht auf und entscheidet keine echten Zugriffe.</p></div><button className="text-button" onClick={() => setPage('boundaries')}>Grenzen ansehen <span aria-hidden="true">↗</span></button></section>
  </>
}

function ConceptCard({ number, title, tag, text, icon, onClick }: { number: string; title: string; tag: string; text: string; icon: string; onClick: () => void }) {
  return <button className="concept-card" onClick={onClick}><div className="concept-card-top"><span className="concept-icon" aria-hidden="true">{icon}</span><span className="concept-number">{number}</span></div><span className="concept-tag">{tag}</span><h3>{title}</h3><p>{text}</p><span className="card-link">Beispiel ansehen <span aria-hidden="true">→</span></span></button>
}

function Groups({ selectedGroup, setSelectedGroup, extraMember, setExtraMember }: { selectedGroup: string; setSelectedGroup: (id: string) => void; extraMember: boolean; setExtraMember: (value: boolean) => void }) {
  const group = demoGroups.find((item) => item.id === selectedGroup)!
  const members = group.users.map((id) => demoUsers.find((user) => user.id === id)!)
  const nestedGroupId = group.groups[0]
  const nestedGroup = nestedGroupId ? demoGroups.find((item) => item.id === nestedGroupId) : undefined
  return <div className="content-grid two-column">
    <section className="surface-card group-browser"><div className="card-heading"><div><span className="section-eyebrow">ORGANISATION</span><h2>Gruppenstruktur</h2></div><span className="count-badge">03 Gruppen</span></div>
      <label className="field-label" htmlFor="group-select">Gruppe auswählen</label><select id="group-select" value={selectedGroup} onChange={(event) => setSelectedGroup(event.target.value)}>{demoGroups.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select>
      <div className="member-list"><h3>Direkte Mitglieder</h3>{members.map((user) => <div className="member-row" key={user.id}><span className="person-avatar">{user.name[0]}</span><span><strong>{user.name}</strong><small>{user.role} · fiktiver Benutzer</small></span><span className="member-type">BENUTZER</span></div>)}{extraMember && <div className="member-row simulated"><span className="person-avatar">S</span><span><strong>Sam Beispiel</strong><small>Nur im flüchtigen Demo-Zustand</small></span><span className="member-type">DEMO</span></div>}</div>
      {nestedGroup && nestedGroupId ? <div className="nested-link"><span className="tree-connector" aria-hidden="true">└─</span><div><span className="member-type">DIREKTE GRUPPENMITGLIEDSCHAFT</span><strong>{nestedGroup.name}</strong><small>Diese Gruppe ist Mitglied, kein Benutzer.</small></div><button className="small-button" onClick={() => setSelectedGroup(nestedGroupId)}>Öffnen <span aria-hidden="true">→</span></button></div> : <p className="empty-note">Keine direkt enthaltenen Gruppen.</p>}
      <button className="secondary-button full-button" onClick={() => setExtraMember(!extraMember)}>{extraMember ? 'Demo-Mitglied entfernen' : 'Beispiel-Mitglied hinzufügen'} <span aria-hidden="true">{extraMember ? '−' : '+'}</span></button>
      <p className="simulation-caption" aria-live="polite">{extraMember ? 'Simuliert: Nur diese Ansicht wurde verändert. Zurücksetzen stellt die Fixtures wieder her.' : 'Interaktionen ändern ausschließlich den flüchtigen Beispieldatensatz.'}</p>
    </section>
    <section className="surface-card tree-card"><div className="card-heading"><div><span className="section-eyebrow">MITGLIEDSCHAFTSPFAD</span><h2>Von Team zu Team</h2></div><span className="tree-symbol" aria-hidden="true">⌘</span></div>
      <ol className="tree-list" aria-label={`Mitgliedschaftspfad für ${group.name}`}><li><span className="tree-node">G</span><div><strong>{group.name}</strong><small>Ausgewählte Gruppe · {members.length} direkte {members.length === 1 ? 'Person' : 'Personen'}</small></div><span className="direct-tag">AUSGEWÄHLT</span></li>{members.map((user) => <li className="tree-user" key={user.id}><span className="tree-node user-node">{user.name[0]}</span><div><strong>{user.name}</strong><small>Direktes Mitglied von {group.name}</small></div></li>)}{group.groups.map((groupId) => <GroupTreeBranch key={groupId} groupId={groupId} depth={1} />)}</ol>
      <div className="info-callout"><span aria-hidden="true">ⓘ</span><p>Ein Gruppenmitglied kann selbst eine Gruppe sein. Mitglieder der Untergruppe werden dadurch <strong>nicht</strong> zu direkten Mitgliedern von {group.name}.</p></div>
      <div className="fiction-note">Alle Namen und Strukturen sind frei erfundene Beispieldaten.</div>
    </section>
  </div>
}

function GroupTreeBranch({ groupId, depth }: { groupId: string; depth: number }) {
  const group = demoGroups.find((item) => item.id === groupId)!
  const members = group.users.map((id) => demoUsers.find((user) => user.id === id)!)
  return <>
    <li className={`tree-branch ${depth > 1 ? 'level-two' : ''}`}><span className="tree-node">G</span><div><strong>{group.name}</strong><small>{depth === 1 ? 'Direkte Gruppenmitgliedschaft' : 'Verschachtelte Gruppenmitgliedschaft'}</small></div></li>
    {members.map((user) => <li className="tree-user" key={user.id}><span className="tree-node user-node">{user.name[0]}</span><div><strong>{user.name}</strong><small>Direktes Mitglied von {group.name}</small></div></li>)}
    {group.groups.map((nestedGroupId) => <GroupTreeBranch key={nestedGroupId} groupId={nestedGroupId} depth={depth + 1} />)}
  </>
}

function Roles({ expanded, setExpanded }: { expanded: boolean; setExpanded: (value: boolean) => void }) {
  return <div className="content-grid two-column">
    <section className="surface-card role-card"><div className="card-heading"><div><span className="section-eyebrow">KOMPOSITION</span><h2>Rollen sind Bausteine</h2></div><span className="count-badge">3 Ebenen</span></div><p className="card-intro">Eine Rolle kann direkte Rechte und weitere Rollen enthalten. Der Pfad bleibt sichtbar.</p>
      <div className="role-tree"><div className="role-node primary-role"><span className="role-symbol">R</span><span><strong>Projektleser</strong><small>Rolle · auf Projekt Aurora vergeben</small></span><span className="root-pill">GRANT</span></div><div className="role-children"><div className="role-node right-node"><span className="permission-symbol">✓</span><span><strong>PROJECT_OVERVIEW_READ</strong><small>Direktes Recht</small></span><span className="type-label">RECHT</span></div><div className="role-node nested-role"><span className="role-symbol muted-role">R</span><span><strong>Dokumentenleser</strong><small>Enthaltene Rolle</small></span><span className="type-label">ROLLE</span></div>{expanded && <div className="role-children inner-children"><div className="role-node right-node"><span className="permission-symbol">✓</span><span><strong>DOCUMENT_READ</strong><small>Enthalten über Dokumentenleser</small></span><span className="type-label">RECHT</span></div></div>}</div></div>
      <button className="secondary-button full-button" onClick={() => setExpanded(!expanded)}>{expanded ? 'Untergeordnete Inhalte einklappen' : 'Hierarchie weiter aufklappen'} <span aria-hidden="true">{expanded ? '−' : '+'}</span></button><p className="simulation-caption" aria-live="polite">Ansicht geändert – keine Rolle oder Berechtigung wurde tatsächlich verändert.</p>
    </section>
    <section className="surface-card role-explainer"><div className="card-heading"><div><span className="section-eyebrow">SO LIEST DU DEN PFAD</span><h2>Zusammengesetzt, nicht flach</h2></div></div><div className="numbered-explanation"><span>01</span><p><strong>Projektleser</strong> wird für ein konkretes Projekt vergeben.</p></div><div className="numbered-explanation"><span>02</span><p>Die Rolle enthält direkt ein Recht und die weitere Rolle <strong>Dokumentenleser</strong>.</p></div><div className="numbered-explanation"><span>03</span><p><strong>DOCUMENT_READ</strong> ist dadurch erreichbar, aber nicht als direkt vergebenes Recht ausgewiesen.</p></div><div className="info-callout"><span aria-hidden="true">ⓘ</span><p>Rollen und Rechte sind unterschiedliche Elemente. Ein abgeleiteter Pfad ist keine zusätzliche Direktzuweisung.</p></div><div className="fiction-note">Beispielhafte Hierarchie · keine Live-Abfrage</div></section>
  </div>
}

function Permissions({ permissionId, setPermissionId }: { permissionId: (typeof permissionExamples)[number]['id']; setPermissionId: (id: (typeof permissionExamples)[number]['id']) => void }) {
  const example = permissionExamples.find((item) => item.id === permissionId)!
  return <div className="content-grid permission-layout"><section className="surface-card check-card"><div className="card-heading"><div><span className="section-eyebrow">VORBEREITETE SZENARIEN</span><h2>Eine Berechtigung erkunden</h2></div><span className="count-badge">3 Beispiele</span></div><label className="field-label" htmlFor="permission-select">Prüfbeispiel auswählen</label><select id="permission-select" value={permissionId} onChange={(event) => setPermissionId(event.target.value as typeof permissionId)}>{permissionExamples.map((item) => <option key={item.id} value={item.id}>{item.label}</option>)}</select>
      <div className="grant-summary"><div><span className="field-label">SUBJEKT</span><strong>{example.subject}</strong></div><span className="grant-arrow" aria-hidden="true">→</span><div><span className="field-label">ZIEL-OBJEKT</span><strong>{example.target}</strong></div></div><div className="right-chip-row"><span className="right-chip">{example.right}</span><span className="small-label">ANGEFRAGTES RECHT</span></div>
      <div className={`result-panel ${example.allowed ? 'result-allow' : 'result-deny'}`} role="status"><span className="result-icon" aria-hidden="true">{example.allowed ? '✓' : '×'}</span><div><span className="result-kicker">VORBEREITETES DEMO-ERGEBNIS</span><strong>{example.allowed ? 'Berechtigung im Beispiel vorhanden' : 'Keine Berechtigung im Beispiel'}</strong><p>{example.allowed ? 'Der vorbereitete Pfad führt für dieses Ziel zum angefragten Recht.' : 'Für dieses Subjekt und dieses Ziel ist kein passender Grant vorbereitet.'}</p></div><span className="result-word">{example.allowed ? 'JA' : 'NEIN'}</span></div>
    </section><section className="surface-card derivation-card"><div className="card-heading"><div><span className="section-eyebrow">NACHVOLLZIEHBARE ABLEITUNG</span><h2>Warum dieses Ergebnis?</h2></div></div><ol className="derivation-list">{example.path.map((step, index) => <li key={step}><span className="step-number">0{index + 1}</span><p>{step}</p></li>)}</ol><div className="boundary-callout"><strong>Wichtig: das Ziel zählt.</strong><p>Ein Grant auf einem Objekt gilt nicht automatisch für ein anderes. Dieses Ergebnis ist eine vorbereitete Illustration – keine Prüfung durch die Java-Bibliothek.</p></div></section></div>
}

function Protection({ protectionCase, setProtectionCase }: { protectionCase: string; setProtectionCase: (value: string) => void }) {
  const scenarios: Record<string, { title: string; result: string; explanation: string; icon: string }> = {
    indirect: { title: 'Letzten Admin indirekt entfernen', result: 'Abgelehnt · letzter Administrator bleibt erhalten', explanation: 'Eine Gruppen- oder Rollenänderung würde dem einzigen Administrator mittelbar das Admin-Recht entziehen. Auch dieser indirekte Pfad ist geschützt.', icon: '⊘' },
    delete: { title: 'Einzigen Administrator löschen', result: 'Abgelehnt · Löschung nicht ausgeführt', explanation: 'Das System verhindert, dass der letzte Administrator gelöscht wird. Die Beispieldaten bleiben unverändert.', icon: '⊘' },
    revoke: { title: 'Admin-Recht direkt entziehen', result: 'Abgelehnt · Admin-Recht bleibt erhalten', explanation: 'Der letzte Administrator kann sein Admin-Recht nicht verlieren – auch nicht durch eine direkte Entziehung.', icon: '⊘' },
    system: { title: 'Geschützte Systemrolle ändern', result: 'Abgelehnt · Systemobjekt geschützt', explanation: 'Vordefinierte Systemobjekte wie die Administrationsrolle sind geschützt und nicht frei veränderbar.', icon: '◇' },
    anonymous: { title: 'Ohne Anmeldung verwalten', result: 'Abgelehnt · Anmeldung erforderlich', explanation: 'Verwaltungsaktionen sind geschützt. Ohne Anmeldung wird keine Verwaltungsaktion ausgeführt.', icon: '⌑' },
    missing: { title: 'Aktion ohne passendes Recht', result: 'Abgelehnt · Berechtigung fehlt', explanation: 'Ein angemeldeter Akteur benötigt für die jeweilige Aktion das passende Recht am Ziel.', icon: '⌑' },
  }
  const selected = scenarios[protectionCase]
  return <div className="content-grid two-column"><section className="surface-card protection-card"><div className="card-heading"><div><span className="section-eyebrow">VORBEREITETE SCHUTZFÄLLE</span><h2>Was soll die Demo zeigen?</h2></div><span className="count-badge">Szenario</span></div><label className="field-label" htmlFor="protection-select">Beispiel auswählen</label><select id="protection-select" value={protectionCase} onChange={(event) => setProtectionCase(event.target.value)}><option value="indirect">Letzten Admin indirekt entfernen</option><option value="delete">Einzigen Administrator löschen</option><option value="revoke">Admin-Recht direkt entziehen</option><option value="system">Geschützte Systemrolle ändern</option><option value="anonymous">Ohne Anmeldung verwalten</option><option value="missing">Aktion ohne passendes Recht</option></select><div className="admin-state"><span className="admin-avatar">A</span><div><strong>Ein Administrator im Beispiel</strong><small>Fiktiver Ausgangszustand · unverändert</small></div><span className="protected-tag">GESCHÜTZT</span></div><p className="fiction-note">Es wird keine Aktion ausgeführt. Nur das Erklärbeispiel wechselt.</p></section><section className="surface-card outcome-card"><span className="section-eyebrow">SIMULIERTER SZENARIO-AUSGANG</span><div className="protection-result-icon" aria-hidden="true">{selected.icon}</div><h2>{selected.result}</h2><p>{selected.explanation}</p><div className="preserved-state"><span aria-hidden="true">✓</span><span><strong>Ausgangszustand erhalten</strong><small>{selected.title}</small></span></div><div className="boundary-callout"><strong>Selbstschutz statt Selbstsperre.</strong><p>Die Bibliothek schützt Verwaltungsaktionen durch eigene Zugriffsregeln und erhält den letzten Administrator auch bei indirekten Änderungen.</p></div></section></div>
}

function LoginProtectionContent({ attempts, setAttempts, mode, setMode }: { attempts: number; setAttempts: (value: number | ((current: number) => number)) => void; mode: 'standard' | 'custom'; setMode: (value: 'standard' | 'custom') => void }) {
  const threshold = mode === 'standard' ? 5 : 3
  const blocked = attempts >= threshold
  return <div className="content-grid login-layout"><section className="surface-card lockout-card"><div className="card-heading"><div><span className="section-eyebrow">PASSWORTFREIE SIMULATION</span><h2>Fehlversuche im Zeitfenster</h2></div><span className="account-chip"><span className="status-dot" /> PRO KONTO</span></div><label className="field-label" htmlFor="lockout-config">Beispielkonfiguration</label><select id="lockout-config" value={mode} onChange={(event) => { setMode(event.target.value as typeof mode); setAttempts(0) }}><option value="standard">Standard · 5 Versuche / 15 Minuten</option><option value="custom">Konfiguriert · 3 Versuche / 10 Minuten</option></select><div className="lockout-stats"><div><span>SCHWELLE</span><strong>{threshold} <small>Fehlversuche</small></strong></div><div><span>GLEITENDES ZEITFENSTER</span><strong>{mode === 'standard' ? '15' : '10'} <small>Minuten</small></strong></div><div><span>SPERRDAUER</span><strong>{mode === 'standard' ? '15' : '5'} <small>Minuten</small></strong></div></div><div className="attempt-heading"><strong>Beispielversuche</strong><span>{attempts} von {threshold}</span></div><div className="attempt-track" aria-label={`${attempts} von ${threshold} Fehlversuchen`}>{Array.from({ length: threshold }, (_, index) => <span key={index} className={index < attempts ? 'attempt-dot filled' : 'attempt-dot'} />)}</div><button className="primary-button attempt-button" onClick={() => setAttempts((current) => Math.min(current + 1, threshold))} disabled={blocked}>{blocked ? 'Konto im Beispiel gesperrt' : 'Fehlversuch simulieren'} <span aria-hidden="true">→</span></button><div className={`generic-message ${blocked ? 'locked-message' : ''}`} role="status"><span aria-hidden="true">{blocked ? '⊘' : 'ⓘ'}</span><p>{blocked ? `Demo: Konto für ${mode === 'standard' ? '15' : '5'} Minuten gesperrt.` : 'Demo-Antwort: Anmeldung nicht möglich. Die Fehlermeldung bleibt auch bei unbekanntem Benutzernamen oder gesperrtem Konto gleich.'}</p></div></section><section className="surface-card lockout-info"><div className="card-heading"><div><span className="section-eyebrow">WAS DIE BIBLIOTHEK TUT</span><h2>Schutz pro Konto</h2></div><span className="lock-icon" aria-hidden="true">◷</span></div><div className="security-fact"><span className="fact-check">✓</span><p>Standard: <strong>5 Fehlversuche</strong> innerhalb eines gleitenden <strong>15-Minuten-Fensters</strong>, danach <strong>15 Minuten Sperre</strong>.</p></div><div className="security-fact"><span className="fact-check">✓</span><p>Die Werte sind konfigurierbar. Gezählt wird pro Konto – <strong>nicht</strong> nach IP-Adresse.</p></div><div className="security-fact"><span className="fact-check">✓</span><p>Unbekannte Benutzernamen werden nicht gespeichert. Unbekannte und gesperrte Konten erhalten dieselbe generische Fehlermeldung.</p></div><div className="info-callout"><span aria-hidden="true">ⓘ</span><p>Hier gibt es kein Login: Es werden weder Passwörter noch Tokens abgefragt oder geprüft.</p></div></section></div>
}

function LoginProtection({ attempts, setAttempts, mode, setMode }: { attempts: number; setAttempts: (value: number | ((current: number) => number)) => void; mode: 'standard' | 'custom'; setMode: (value: 'standard' | 'custom') => void }) {
  const threshold = mode === 'standard' ? 5 : 3
  const blocked = attempts >= threshold
  const lockoutDuration = mode === 'standard' ? '15' : '5'

  return <>
    <LoginProtectionContent attempts={attempts} setAttempts={setAttempts} mode={mode} setMode={setMode} />
    <section className="surface-card login-response-card" aria-label="Generische Demo-Login-Antwort">
      {blocked && <div className="generic-message locked-message" role="status" aria-label="Demo-Sperrstatus"><span aria-hidden="true">⊘</span><p>Demo-Sperrstatus: Konto für {lockoutDuration} Minuten gesperrt.</p></div>}
      <div className="generic-message" role="status" aria-label="Generische Login-Antwort"><span aria-hidden="true">ⓘ</span><p>Demo-Antwort: Anmeldung nicht möglich. Bitte prüfe deine Angaben.</p></div>
      <p className="simulation-caption">Unbekannte Benutzernamen werden nicht gespeichert. Diese gleiche generische Antwort gilt auch für gesperrte Konten.</p>
    </section>
  </>
}

function Boundaries() {
  return <div className="content-grid boundaries-layout"><section className="surface-card audit-card"><div className="card-heading"><div><span className="section-eyebrow">AUDIT · FIKTIVE ILLUSTRATION</span><h2>Nachvollziehbarkeit mit klarer Grenze</h2></div><span className="illustration-tag">BEISPIEL · NICHT LIVE</span></div><p className="card-intro">Audit-Ereignisse werden in der Bibliothek persistiert. Diese beispielhafte Zeile stammt jedoch nicht aus einer Abfrage oder einer Aktion in diesem Showcase.</p><div className="audit-row"><span className="audit-symbol" aria-hidden="true">✓</span><div><div className="audit-line"><strong>GROUP_MEMBER_ADD</strong><span className="allowed-tag">SUCCESS</span></div><p>Beispielakteur · Gruppe „Produktteam“</p><small>Fiktive Illustration · ohne Geheimnisse</small></div><span className="audit-time">Beispiel</span></div><div className="audit-details"><div><strong>Erfolgsereignis</strong><p>Wird gemeinsam mit der erfolgreichen Fachänderung gespeichert.</p></div><div><strong>Denial oder Fehler</strong><p>Wird unabhängig von einer Fachänderung persistiert.</p></div></div><div className="boundary-callout"><strong>Persistiert heißt nicht abfragbar.</strong><p>Audit-Abfragen sind nicht Teil der Use-Case-API. Das Showcase bietet keine Audit-Suche und zeigt keine Live-Auditdaten.</p></div></section><section className="surface-card integration-card"><div className="card-heading"><div><span className="section-eyebrow">FÜR EINBETTENDE ANWENDUNGEN</span><h2>Was du selbst verantwortest</h2></div><span className="integration-symbol" aria-hidden="true">↗</span></div><div className="responsibility-list"><div><span className="responsibility-icon">01</span><p><strong>Web-Authentifizierung</strong><small>Die Bibliothek ist kein SSO-Anbieter.</small></p><span className="not-included">NICHT ENTHALTEN</span></div><div><span className="responsibility-icon">02</span><p><strong>Web-Sitzungen</strong><small>Kein verteilter Web-Sessiondienst; Bibliothekssitzungen gelten je Thread.</small></p><span className="not-included">NICHT ENTHALTEN</span></div><div><span className="responsibility-icon">03</span><p><strong>Audit-Zugriff &amp; Aufbewahrung</strong><small>Verantwortung von Datenbank- und Anwendungsbetrieb.</small></p><span className="not-included">SEPARAT</span></div></div><div className="integration-note"><span aria-hidden="true">⌘</span><p>Das Showcase stellt weder Anmeldung noch API, Audit-Abfrage oder Verbindung zur Java-Bibliothek bereit.</p></div></section></div>
}

export default App
