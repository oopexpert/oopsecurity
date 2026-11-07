import { FormEvent, ReactNode, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Api, ApiError, Login } from './api'

type Section = 'records' | 'relationships' | 'permissions' | 'queries' | 'objects'
type RecordKind = 'users' | 'groups' | 'rights' | 'roles'
type Entity = Record<string, unknown> & { id?: number | { value: number }; name?: string; username?: string; label?: string }
type EntityOption = { id: number; label: string; type: string }
type CatalogItem = { id: number; typeId: string; label: string }
type ReferenceData = { users: Entity[]; groups: Entity[]; rights: Entity[]; roles: Entity[]; objects: CatalogItem[] }
type Status = 'idle' | 'loading' | 'ready' | 'error'

const navigation: { id: Section; title: string; description: string }[] = [
  { id: 'records', title: 'Datensätze', description: 'Benutzer, Gruppen, Rechte und Rollen verwalten.' },
  { id: 'relationships', title: 'Beziehungen', description: 'Gruppenmitgliedschaften und Rolleninhalt pflegen.' },
  { id: 'permissions', title: 'Berechtigungen', description: 'Zugriffsrechte vergeben und für Benutzer oder Gruppen ansehen.' },
  { id: 'queries', title: 'Zugriffe prüfen', description: 'Eine Zugriffsfrage stellen und das Ergebnis nachvollziehen.' },
  { id: 'objects', title: 'Demo-Objekte', description: 'Objekte aus dem verfügbaren Katalog registrieren oder abmelden.' },
]
const recordKinds: { id: RecordKind; title: string; endpoint: string }[] = [
  { id: 'users', title: 'Benutzer', endpoint: '/users' }, { id: 'groups', title: 'Gruppen', endpoint: '/groups' },
  { id: 'rights', title: 'Rechte', endpoint: '/rights' }, { id: 'roles', title: 'Rollen', endpoint: '/roles' },
]
const emptyReferences: ReferenceData = { users: [], groups: [], rights: [], roles: [], objects: [] }

export function App() {
  const api = useMemo(() => new Api(), [])
  const [login, setLogin] = useState<Login | null>(null)
  const [section, setSection] = useState<Section>('records')
  const [recordKind, setRecordKind] = useState<RecordKind>('users')
  const [records, setRecords] = useState<Entity[]>([])
  const [recordStatus, setRecordStatus] = useState<Status>('idle')
  const [references, setReferences] = useState<ReferenceData>(emptyReferences)
  const [referenceStatus, setReferenceStatus] = useState<Status>('idle')
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [passwordRequired, setPasswordRequired] = useState(false)
  const [busy, setBusy] = useState(false)
  const [resetOpen, setResetOpen] = useState(false)
  const [resetBusy, setResetBusy] = useState(false)
  const mutationLock = useRef(false)
  const resetLock = useRef(false)
  const [deleteTarget, setDeleteTarget] = useState<{ item: Entity; label: string; kind: RecordKind } | null>(null)
  const [focusReturn, setFocusReturn] = useState<HTMLElement | null>(null)
  const recordLoadVersion = useRef(0)
  const recordContext = useRef({ section, recordKind })
  const [recordFormDirty, setRecordFormDirty] = useState(false)

  const run = useCallback(async (action: () => Promise<void>, success?: string): Promise<boolean> => {
    if (mutationLock.current || resetLock.current) return false
    mutationLock.current = true
    setError('')
    setMessage('')
    setBusy(true)
    try {
      await action()
      if (success) setMessage(success)
      return true
    } catch (reason) {
      setError(friendlyError(reason))
      return false
    } finally {
      mutationLock.current = false
      setBusy(false)
    }
  }, [busy])

  const loadRecords = useCallback(async (kind: RecordKind) => {
    if (recordContext.current.section !== 'records' || recordContext.current.recordKind !== kind) return
    const requestVersion = ++recordLoadVersion.current
    setRecordStatus('loading')
    try {
      const result = await api.request<unknown>(recordKinds.find(item => item.id === kind)!.endpoint)
      if (!isCurrentRecordLoad(requestVersion, kind, recordLoadVersion.current, recordContext.current)) return
      setRecords(asEntityList(result))
      setRecordStatus('ready')
    } catch (reason) {
      if (!isCurrentRecordLoad(requestVersion, kind, recordLoadVersion.current, recordContext.current)) return
      setRecordStatus('error')
      throw reason
    }
  }, [api])

  const loadReferences = useCallback(async () => {
    setReferenceStatus('loading')
    try {
      const [users, groups, rights, roles, objectResponse] = await Promise.all([
        api.request<unknown>('/users'), api.request<unknown>('/groups'), api.request<unknown>('/rights'),
        api.request<unknown>('/roles'), api.request<unknown>('/secured-objects/catalog'),
      ])
      const objectItems = readList(objectResponse)
      const objects = objectItems.flatMap(item => {
        const id = readNumber(item.id)
        return id === undefined || typeof item.typeId !== 'string' || typeof item.label !== 'string' ? [] : [{ id, typeId: item.typeId, label: item.label }]
      })
      setReferences({ users: asEntityList(users), groups: asEntityList(groups), rights: asEntityList(rights), roles: asEntityList(roles), objects })
      setReferenceStatus('ready')
    } catch (reason) {
      setReferenceStatus('error')
      throw reason
    }
  }, [api])

  const refresh = useCallback(async () => {
    if (!login || passwordRequired) return
    setError('')
    try {
      if (section === 'records') await loadRecords(recordKind)
      else if (['relationships', 'permissions', 'queries', 'objects'].includes(section)) await loadReferences()
    } catch (reason) {
      setError(friendlyError(reason))
    }
  }, [login, passwordRequired, section, recordKind, loadRecords, loadReferences])

  useEffect(() => {
    let active = true
    void api.current().then(async result => {
      if (!active || !result.login) return
      setLogin(result.login)
      try {
        await api.request(`/users/${result.login.userId}`)
      } catch (reason) {
        if (active && isPasswordChangeRequired(reason)) setPasswordRequired(true)
        else if (active) setError(friendlyError(reason))
      }
    }).catch(() => undefined)
    return () => { active = false }
  }, [api])

  useEffect(() => { void refresh() }, [refresh])

  useEffect(() => {
    if (!resetOpen && !deleteTarget && focusReturn) {
      focusReturn.focus()
      setFocusReturn(null)
    }
  }, [resetOpen, deleteTarget, focusReturn])

  useEffect(() => {
    function markFormChanged(event: Event) {
      const field = event.target
      if (section !== 'records' || !(field instanceof HTMLInputElement) || !field.closest('#task')) return
      if (field.name === 'name' || field.name === 'password') setRecordFormDirty(true)
    }
    function clearAfterExplicitCancel(event: Event) {
      const target = event.target
      if (target instanceof HTMLButtonElement && target.textContent?.trim() === 'Abbrechen' && target.closest('#task')) setRecordFormDirty(false)
    }
    document.addEventListener('input', markFormChanged, true)
    document.addEventListener('change', markFormChanged, true)
    document.addEventListener('click', clearAfterExplicitCancel, true)
    return () => {
      document.removeEventListener('input', markFormChanged, true)
      document.removeEventListener('change', markFormChanged, true)
      document.removeEventListener('click', clearAfterExplicitCancel, true)
    }
  }, [section])

  async function submitLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const loggedIn = await run(async () => {
      const result = await api.login(String(data.get('username')), String(data.get('password')))
      setLogin(result)
      try { await api.request(`/users/${result.userId}`); setPasswordRequired(false) }
      catch (reason) { if (isPasswordChangeRequired(reason)) setPasswordRequired(true); else throw reason }
    }, 'Anmeldung erfolgreich.')
    if (!loggedIn) setLogin(null)
  }

  async function submitPassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    await run(async () => {
      await api.request('/auth/password', 'POST', { oldPassword: data.get('oldPassword'), newPassword: data.get('newPassword') })
      setPasswordRequired(false)
      form.reset()
    }, 'Passwort wurde geändert.')
  }

  async function submitCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    const body = recordKind === 'users'
      ? { username: data.get('name'), password: data.get('password') }
      : { name: data.get('name') }
    const saved = await run(async () => {
      await api.request(recordKinds.find(item => item.id === recordKind)!.endpoint, 'POST', body)
      await loadRecords(recordKind)
    }, `${singularRecordName(recordKind)} wurde angelegt.`)
    if (saved) { form.reset(); setRecordFormDirty(false) }
    return saved
  }

  async function update(item: Entity, name: string, password: string): Promise<boolean> {
    const id = readNumber(item.id)
    if (id === undefined) return false
    const saved = await run(async () => {
      const isUser = recordKind === 'users'
      await api.request(`/${recordKind}/${id}`, isUser ? 'PUT' : 'PATCH', isUser ? { username: name, newPassword: password || null } : { name })
      await loadRecords(recordKind)
    }, 'Änderungen wurden gespeichert.')
    if (saved) setRecordFormDirty(false)
    return saved
  }

  async function removeRecord() {
    if (!deleteTarget) return
    const id = readNumber(deleteTarget.item.id)
    if (id === undefined) return
    const kind = deleteTarget.kind
    const removed = await run(async () => {
      await api.request(`/${kind}/${id}`, 'DELETE')
      await loadRecords(kind)
    }, 'Der Eintrag wurde gelöscht.')
    if (removed) setDeleteTarget(null)
  }

  async function logout() {
    await run(async () => {
      await api.request('/auth/logout', 'POST')
      api.csrf = ''
      setLogin(null)
      setPasswordRequired(false)
      setRecords([])
    }, 'Abgemeldet.')
  }

  async function reset() {
    if (resetLock.current || mutationLock.current) return
    resetLock.current = true
    setResetBusy(true)
    setError('')
    try {
      const accepted = await api.request<{ operationId: string }>('/admin/reset', 'POST', { confirm: true })
      setMessage('Neustart angefordert. Alle Sitzungen werden beendet.')
      let status = 'PENDING'
      for (let attempt = 0; attempt < 100 && status === 'PENDING'; attempt++) {
        await new Promise(resolve => setTimeout(resolve, 500))
        const result = await api.request<{ status: string; error?: { message?: string } }>(`/admin/reset/${accepted.operationId}`)
        status = result.status
        if (status === 'FAILED') throw new Error('Der Neustart konnte nicht abgeschlossen werden. Der bisherige Zustand bleibt erhalten.')
        if (status === 'CREDENTIAL_OUTPUT_FAILED') {
          api.csrf = ''
          setLogin(null)
          setRecords([])
          throw new Error('Der Neustart wurde abgebrochen. Der bisherige Zustand bleibt erhalten; das Initialpasswort konnte nicht ausgegeben werden.')
        }
      }
      if (status !== 'COMPLETED') throw new Error('Der Neustart konnte nicht abgeschlossen werden.')
      api.csrf = ''
      setLogin(null)
      setRecords([])
      setMessage('Neuer leerer Zustand gestartet. Das Initialpasswort wurde ausschließlich im Serverterminal ausgegeben.')
    } catch (reason) {
      setError(friendlyError(reason))
    } finally {
      setResetOpen(false)
      resetLock.current = false
      setResetBusy(false)
    }
  }

  function openResetDialog(trigger: HTMLElement) {
    setFocusReturn(trigger)
    setResetOpen(true)
  }

  function changeSection(nextSection: Section) {
    if (section === nextSection) return
    if (recordFormDirty && !window.confirm(`Nicht gespeicherte Eingaben im Formular für ${singularRecordName(recordKind)} gehen verloren, wenn Sie zu „${navigation.find(item => item.id === nextSection)!.title}“ wechseln. Möchten Sie fortfahren?`)) return
    setRecordFormDirty(false)
    if (section === 'records') recordLoadVersion.current++
    recordContext.current.section = nextSection
    setSection(nextSection)
    setError('')
    setMessage('')
  }

  function changeRecordKind(nextKind: RecordKind): boolean {
    if (recordKind === nextKind) return true
    setRecordFormDirty(false)
    recordLoadVersion.current++
    recordContext.current.recordKind = nextKind
    setRecordKind(nextKind)
    setRecords([])
    setRecordStatus('idle')
    setMessage('')
    setError('')
    return true
  }

  if (!login) return <main className="login-shell"><div className="brand-mark">S</div><p className="eyebrow">LOKALE REFERENZANWENDUNG</p><h1>Security Web Admin</h1><p className="muted">Melden Sie sich mit dem beim Serverstart im Terminal ausgegebenen Seed-Zugang an.</p>
      <Notice />{error && <Feedback kind="error">{error}</Feedback>}{message && <Feedback kind="success">{message}</Feedback>}
    <form className="panel form-grid login-form" onSubmit={submitLogin}><label>Benutzername<input autoComplete="username" name="username" required defaultValue="security_admin" /></label><label>Passwort<input autoComplete="current-password" name="password" type="password" required /></label><button disabled={busy}>{busy ? 'Anmeldung läuft …' : 'Anmelden'}</button></form></main>

  const activeSection = navigation.find(item => item.id === section)!
  const interfaceBusy = busy || resetBusy
  return <div className="app-shell"><aside className="sidebar"><a className="brand" href="#start" onClick={event => event.preventDefault()}><div className="brand-mark">S</div><div><strong>Security</strong><small>WEB ADMIN</small></div></a><p className="nav-label">AUFGABEN</p><nav aria-label="Verwaltungsaufgaben">{navigation.map(item => <button key={item.id} className={section === item.id ? 'nav-item active' : 'nav-item'} aria-current={section === item.id ? 'page' : undefined} onClick={() => changeSection(item.id)}>{item.title}</button>)}</nav><div className="sidebar-bottom"><span className="online-dot" /> Nur lokal · Änderungen gelten bis zum Beenden</div></aside>
    <main className="main"><a className="skip-link" href="#task">Zum Inhalt springen</a><header className="topbar"><div><p className="eyebrow">LOKALE SICHERHEITSDEMO</p><h1>{activeSection.title}</h1><p className="muted">{activeSection.description}</p></div><div className="profile"><span className="avatar" aria-hidden="true">{login.username.slice(0, 1).toUpperCase()}</span><span>{login.username}</span><button className="button-quiet" onClick={() => void logout()} disabled={busy}>Abmelden</button></div></header>
      <Notice />
      {passwordRequired ? <section className="panel password-panel"><div className="section-heading"><div><p className="eyebrow">ERSTANMELDUNG</p><h2>Passwortwechsel erforderlich</h2></div></div><p>Vor der Verwaltung muss ein eigenes Passwort festgelegt werden.</p>{error && <Feedback kind="error">{error}</Feedback>}<form className="form-grid" onSubmit={submitPassword}><label>Aktuelles Passwort<input name="oldPassword" type="password" autoComplete="current-password" required /></label><label>Neues Passwort (mindestens 8 Zeichen)<input name="newPassword" type="password" autoComplete="new-password" minLength={8} required /></label><button disabled={busy}>{busy ? 'Wird gespeichert …' : 'Passwort ändern'}</button><button type="button" className="button-quiet" onClick={() => void logout()} disabled={busy}>Abmelden</button></form></section> : <>
        <div className="global-feedback" aria-live="polite">{error && <Feedback kind="error">{error}</Feedback>}{message && <Feedback kind="success">{message}</Feedback>}</div>
        {resetBusy && <Feedback kind="success">Neustart läuft. Sitzungen und Demo-Zustand werden erneuert …</Feedback>}
        <div id="task" tabIndex={-1}>
          {section === 'records' && <RecordTask kind={recordKind} dirty={recordFormDirty} onKindChange={changeRecordKind} onDirtyChange={setRecordFormDirty} records={records} status={recordStatus} busy={interfaceBusy} onCreate={submitCreate} onUpdate={update} onDelete={item => { const trigger = document.activeElement as HTMLElement; setFocusReturn(trigger); setDeleteTarget({ item, label: entityLabel(recordKind, item), kind: recordKind }) }} onRefresh={() => void refresh()} />}
          {section === 'relationships' && <RelationshipTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
          {section === 'permissions' && <PermissionTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
          {section === 'queries' && <QueryTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
          {section === 'objects' && <ObjectTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
        </div>
      </>}
      <footer><span>Beim Beenden oder Zurücksetzen gehen alle Änderungen verloren.</span><button className="button-danger" onClick={event => openResetDialog(event.currentTarget)} disabled={busy || resetBusy}>Zustand zurücksetzen</button></footer>
    </main>
    {resetOpen && <ConfirmDialog title="Demo-Zustand zurücksetzen?" description={resetBusy ? 'Der neue Zustand wird gestartet. Alle Sitzungen werden beendet. Das Initialpasswort erscheint ausschließlich im Serverterminal.' : 'Alle Demo-Daten und Sitzungen werden verworfen. Ein neues zufälliges Initialpasswort erscheint ausschließlich im Serverterminal.'} confirmLabel={resetBusy ? 'Neustart läuft …' : 'Bestätigen und zurücksetzen'} busy={resetBusy} onCancel={() => setResetOpen(false)} onConfirm={() => void reset()} />}
    {deleteTarget && <ConfirmDialog title="Eintrag löschen?" description={`„${deleteTarget.label}“ wird dauerhaft aus dem aktuellen Demo-Zustand entfernt.`} confirmLabel="Eintrag löschen" busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => void removeRecord()} />}
  </div>
}

function RecordTask({ kind, dirty, onKindChange, onDirtyChange, records, status, busy, onCreate, onUpdate, onDelete, onRefresh }: { kind: RecordKind; dirty: boolean; onKindChange: (kind: RecordKind) => boolean; onDirtyChange: (dirty: boolean) => void; records: Entity[]; status: Status; busy: boolean; onCreate: (event: FormEvent<HTMLFormElement>) => Promise<boolean>; onUpdate: (item: Entity, name: string, password: string) => Promise<boolean>; onDelete: (item: Entity) => void; onRefresh: () => void }) {
  const [mode, setMode] = useState<'list' | 'create'>('list')
  const [editing, setEditing] = useState<number | null>(null)
  function setDirty(dirty: boolean) { onDirtyChange(dirty) }
  function closeForm() { setDirty(false); setMode('list'); setEditing(null) }
  function confirmTransition(destination: string) {
    return !dirty || window.confirm(`Nicht gespeicherte Eingaben im Formular für ${singularRecordName(kind)} gehen verloren, wenn Sie ${destination} wechseln. Möchten Sie fortfahren?`)
  }
  const selectedKind = recordKinds.find(item => item.id === kind)!
  return <>
    <section className="panel task-panel"><div className="section-heading"><div><p className="eyebrow">DATEN VERWALTEN</p><h2>{selectedKind.title}</h2></div><button className="button-quiet" onClick={onRefresh} disabled={status === 'loading'}>Aktualisieren</button></div>
      <div className="task-toolbar"><label>Einträge verwalten<select value={kind} onChange={event => { const nextKind = event.target.value as RecordKind; if (dirty && !window.confirm(`Nicht gespeicherte Eingaben im Formular für ${singularRecordName(kind)} gehen verloren, wenn Sie zu ${recordKinds.find(item => item.id === nextKind)!.title} wechseln. Möchten Sie fortfahren?`)) { event.currentTarget.value = kind; return } if (onKindChange(nextKind)) closeForm() }}>{recordKinds.map(item => <option value={item.id} key={item.id}>{item.title}</option>)}</select></label><div className="action-row"><button type="button" className={mode === 'create' ? 'button-secondary selected' : 'button-primary'} onClick={() => { if (!confirmTransition('zu einem neuen Formular')) return; setDirty(false); setMode('create'); setEditing(null) }}>Neu anlegen</button></div></div>
    </section>
    {mode === 'create' ? <section className="panel"><div className="section-heading"><div><p className="eyebrow">NEUER DATENSATZ</p><h2>{singularRecordName(kind)} anlegen</h2></div></div><CreateRecordForm kind={kind} busy={busy} onSubmit={onCreate} onCancel={() => setMode('list')} /></section> : <section className="panel data-panel"><div className="section-heading"><div><p className="eyebrow">ÜBERSICHT</p><h2>{selectedKind.title} <span className="count">{status === 'ready' ? records.length : ''}</span></h2></div></div><ListState status={status} count={records.length} onRetry={onRefresh} />{status === 'ready' && records.length > 0 && <ul className="record-list">{records.map((item, index) => <li className="record-card" key={`${kind}-${readNumber(item.id) ?? index}`}>{editing === index ? <form className="edit-record form-grid" onSubmit={event => { event.preventDefault(); const data = new FormData(event.currentTarget); void onUpdate(item, String(data.get('name')), String(data.get('password') ?? '')).then(saved => { if (saved) setEditing(null) }) }}><label>{kind === 'users' ? 'Benutzername' : 'Name'}<input name="name" defaultValue={entityName(kind, item)} required maxLength={kind === 'users' ? 30 : 100} aria-describedby={`record-name-help-${index}`} /></label>{kind === 'users' && <label>Neues Passwort (optional)<input name="password" type="password" minLength={8} autoComplete="new-password" /></label>}<p id={`record-name-help-${index}`} className="field-help">Änderungen werden erst beim Speichern übernommen.</p><div className="action-row"><button className="button-primary" disabled={busy}>{busy ? 'Wird gespeichert …' : 'Speichern'}</button><button type="button" className="button-secondary" onClick={() => setEditing(null)} disabled={busy}>Abbrechen</button></div></form> : <><div><strong>{entityLabel(kind, item)}</strong><p className="record-description">{recordDescription(kind, item)}</p></div><div className="action-row"><button className="button-secondary" onClick={() => setEditing(index)} disabled={busy}>Bearbeiten</button><button className="text-danger" onClick={() => onDelete(item)} disabled={busy}>Löschen</button></div></>}</li>)}</ul>}</section>}
  </>
}

function CreateRecordForm({ kind, busy, onSubmit, onCancel, onDirtyChange }: { kind: RecordKind; busy: boolean; onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<boolean>; onCancel: () => void; onDirtyChange?: (dirty: boolean) => void }) {
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  async function submit(event: FormEvent<HTMLFormElement>) {
    if (await onSubmit(event)) onCancel()
  }
  function reportInvalid(event: FormEvent<HTMLFormElement>) {
    const field = event.target as HTMLInputElement
    if (field.name === 'name' && field.validity.valueMissing) setFieldErrors(current => ({ ...current, name: kind === 'users' ? 'Bitte einen Benutzernamen eingeben.' : 'Bitte einen Namen eingeben.' }))
    if (field.name === 'password' && (field.validity.valueMissing || field.validity.tooShort)) setFieldErrors(current => ({ ...current, password: 'Bitte ein Initialpasswort mit mindestens 8 Zeichen eingeben.' }))
  }
  return <form className="form-grid" onChange={() => onDirtyChange?.(true)} onSubmit={event => void submit(event)} onInvalid={reportInvalid}>
    <Field label={kind === 'users' ? 'Benutzername' : 'Name'} name="name" required maxLength={kind === 'users' ? 30 : 100} error={fieldErrors.name} />
    {kind === 'users' && <Field label="Initialpasswort" name="password" type="password" autoComplete="new-password" required minLength={8} help="Mindestens 8 Zeichen." error={fieldErrors.password} />}
    <div className="action-row"><button className="button-primary" disabled={busy}>{busy ? 'Wird gespeichert …' : `${kind === 'users' ? 'Benutzer' : kind === 'groups' ? 'Gruppe' : kind === 'rights' ? 'Recht' : 'Rolle'} anlegen`}</button><button type="button" className="button-secondary" onClick={onCancel} disabled={busy}>Abbrechen</button></div>
  </form>
}

function RelationshipTask({ api, references, status, busy, run, onRefresh }: TaskProps) {
  const [kind, setKind] = useState<'groups' | 'roles'>('groups')
  const [relationType, setRelationType] = useState('USER')
  const [action, setAction] = useState<'add' | 'remove'>('add')
  const [query, setQuery] = useState('')
  const [collectionId, setCollectionId] = useState('')
  const [targetId, setTargetId] = useState('')
  const lists = kind === 'groups' ? references.groups : references.roles
  const targets = kind === 'groups' ? relationType === 'USER' ? references.users : references.groups : relationType === 'RIGHT' ? references.rights : references.roles
  const targetKind = kind === 'groups' ? relationType === 'USER' ? 'users' : 'groups' : relationType === 'RIGHT' ? 'rights' : 'roles'
  const collectionLabel = kind === 'groups' ? 'Gruppe' : 'Rolle'
  const memberLabel = kind === 'groups' ? 'Mitglied' : 'Bestandteil'
  const isReady = status === 'ready' && lists.length > 0 && targets.length > 0
  const selectedCollection = lists.find(item => String(readNumber(item.id)) === collectionId)
  const existingRelations = selectedCollection && Array.isArray(kind === 'groups' ? selectedCollection.members : selectedCollection.containedRights)
    ? (kind === 'groups' ? selectedCollection.members : selectedCollection.containedRights) as unknown[]
    : []
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const selectedAction = String(data.get('action')) === 'remove' ? 'remove' : 'add'
    const collectionId = String(data.get('collectionId'))
    const targetId = String(data.get('targetId'))
    if (selectedAction === 'remove' && !window.confirm(`Die Zuordnung „${optionLabel(lists, collectionId, kind)}“ und „${optionLabel(targets, targetId, targetKind)}“ wird entfernt. Möchten Sie fortfahren?`)) return
    const saved = await run(async () => {
      const suffix = kind === 'groups' ? `members/${relationType}` : `authorities/${relationType}`
      await api.request(`/${kind}/${collectionId}/${suffix}/${targetId}`, selectedAction === 'remove' ? 'DELETE' : 'PUT')
    }, selectedAction === 'add' ? 'Zuordnung wurde hinzugefügt.' : 'Zuordnung wurde entfernt.')
    if (saved) onRefresh()
  }
  return <section className="panel task-panel"><TaskHeading eyebrow="BEZIEHUNGEN PFLEGEN" title="Zuordnungen verwalten" onRefresh={onRefresh} loading={status === 'loading'} /><div className="mode-switch" role="group" aria-label="Beziehungsaufgabe"><button className={kind === 'groups' ? 'button-secondary selected' : 'button-secondary'} onClick={() => { setKind('groups'); setRelationType('USER') }}>Gruppenmitgliedschaft</button><button className={kind === 'roles' ? 'button-secondary selected' : 'button-secondary'} onClick={() => { setKind('roles'); setRelationType('RIGHT') }}>Rolleninhalt</button></div><p className="muted">Wählen Sie zuerst {kind === 'groups' ? 'eine Gruppe und ein Mitglied' : 'eine Rolle und einen Bestandteil'} aus. Es wird nur diese Zuordnung geändert.</p>
    {status === 'error' ? <LoadError onRetry={onRefresh} /> : status === 'loading' ? <Loading /> : <>
      {lists.length === 0 && <p className="inline-empty">Legen Sie zuerst mindestens eine {collectionLabel.toLowerCase()} an.</p>}{targets.length === 0 && lists.length > 0 && <p className="inline-empty">Für diese Zuordnung sind noch keine passenden Datensätze vorhanden.</p>}
      <form className="form-grid" onSubmit={submit}>
        <SelectField label={collectionLabel} name="collectionId" items={optionsFor(kind, lists)} disabled={!isReady} required value={collectionId} onValueChange={setCollectionId} />
         <OptionGroup label={kind === 'groups' ? 'Mitglied ist' : 'Bestandteil ist'} name="relationType" value={relationType} onChange={value => { setRelationType(value); setTargetId(''); setQuery('') }} options={kind === 'groups' ? [{ value: 'USER', label: 'Benutzer' }, { value: 'GROUP', label: 'Gruppe' }] : [{ value: 'RIGHT', label: 'Recht' }, { value: 'ROLE', label: 'Rolle' }]} />
        <SelectField label={memberLabel} name="targetId" items={optionsFor(targetKind as RecordKind, targets)} disabled={!isReady} required query={query} onQueryChange={setQuery} value={targetId} onValueChange={setTargetId} />
        <OptionGroup label="Aktion" name="action" value={action} onChange={value => setAction(value as 'add' | 'remove')} options={[{ value: 'add', label: 'Hinzufügen' }, { value: 'remove', label: 'Entfernen' }]} />
        <div className="action-row"><button className="button-primary" disabled={busy || !isReady}>{busy ? 'Wird gespeichert …' : action === 'add' ? 'Zuordnung hinzufügen' : 'Zuordnung entfernen'}</button><button type="button" className="button-secondary" disabled={busy} onClick={() => { setAction('add'); setQuery(''); setCollectionId(''); setTargetId('') }}>Auswahl zurücksetzen</button></div>
      </form>
      {selectedCollection && <section className="subtask"><h3>Vorhandene Zuordnungen</h3>{existingRelations.length === 0 ? <p className="inline-empty">Für {entityLabel(kind, selectedCollection)} sind keine Zuordnungen vorhanden.</p> : <ul className="record-list">{existingRelations.map((reference, index) => {
        const relation = isRecord(reference) ? reference : {}
        const type = String(relation.type ?? '')
        const relationId = readNumber(relation.value)
         const label = lookupReference(references, type, relationId)
         const unresolved = label === 'Nicht auflösbare Referenz'
         return <li className="record-card" key={`${type}-${relationId ?? index}`}><div><strong>{unresolved ? 'Zuordnung kann nicht zugeordnet werden' : label}</strong>{unresolved && <p id={`unresolved-relation-${index}`} className="record-description">Die zugehörigen Daten fehlen. Laden Sie die Referenzen neu; bis dahin ist das Entfernen gesperrt.</p>}</div><button className="text-danger" disabled={busy || relationId === undefined || unresolved} aria-describedby={unresolved ? `unresolved-relation-${index}` : undefined} onClick={() => {
           if (relationId === undefined || unresolved || !window.confirm(`„${label}“ wird aus ${entityLabel(kind, selectedCollection)} entfernt. Möchten Sie fortfahren?`)) return
          void run(async () => {
            const suffix = kind === 'groups' ? `members/${type}` : `authorities/${type}`
            await api.request(`/${kind}/${collectionId}/${suffix}/${relationId}`, 'DELETE')
          }, 'Zuordnung wurde entfernt.').then(removed => { if (removed) onRefresh() })
        }}>Zuordnung entfernen</button></li>
      })}</ul>}</section>}
    </>}
  </section>
}

function PermissionTask({ api, references, status, busy, run, onRefresh }: TaskProps) {
  const [subjectSelection, setSubjectSelection] = useState('')
  const [authoritySelection, setAuthoritySelection] = useState('')
  const [targetSelection, setTargetSelection] = useState('')
  const [subjectSearch, setSubjectSearch] = useState('')
  const [authoritySearch, setAuthoritySearch] = useState('')
  const [targetSearch, setTargetSearch] = useState('')
  const [allowedAuthorities, setAllowedAuthorities] = useState<EntityOption[]>([])
  const [allowedAuthorityStatus, setAllowedAuthorityStatus] = useState<Status>('idle')
  const allowedAuthorityRequestVersion = useRef(0)
  const [permissionItems, setPermissionItems] = useState<Entity[]>([])
  const [permissionState, setPermissionState] = useState<Status>('idle')
  const permissionRequestVersion = useRef(0)
  const permissionSelection = useRef({ type: '', id: '' })
  const subjects = [...optionsFor('users', references.users), ...optionsFor('groups', references.groups)].map(item => ({ ...item, value: `${item.type}|${item.id}`, label: `${item.label} (${item.type === 'USER' ? 'Benutzer' : 'Gruppe'})` }))
  const authorities = [...optionsFor('rights', references.rights), ...optionsFor('roles', references.roles)].map(item => ({ ...item, value: `${item.type}|${item.id}`, label: `${item.label} (${item.type === 'RIGHT' ? 'Recht' : 'Rolle'})` }))
  const targets = references.objects.map(item => ({ id: item.id, type: item.typeId, value: `${item.typeId}|${item.id}`, label: `${item.label} (${item.typeId === 'demo.document' ? 'Dokument' : 'Systemobjekt'})` }))
  const ready = status === 'ready' && subjects.length > 0 && targets.length > 0
  async function requestPermissions(type: 'USER' | 'GROUP', id: string, requestVersion: number) {
    const isCurrentRequest = () => requestVersion === permissionRequestVersion.current
      && type === permissionSelection.current.type
      && id === permissionSelection.current.id
    try {
      const result = await api.request<unknown>(`/permissions?${new URLSearchParams({ subjectType: type, subjectId: id })}`)
      if (!isCurrentRequest()) return
      setPermissionItems(asEntityList(result))
      setPermissionState('ready')
    } catch {
      if (!isCurrentRequest()) return
      setPermissionState('error')
    }
  }
  async function loadPermissions(selection: string) {
    const { type, id } = splitSelection(selection)
    if ((type !== 'USER' && type !== 'GROUP') || !id) return
    const requestVersion = ++permissionRequestVersion.current
    permissionSelection.current = { type, id }
    setSubjectSelection(selection)
    setPermissionState('loading')
    await requestPermissions(type, id, requestVersion)
  }
  function choosePermissionSubject(selection: string) {
    setSubjectSelection(selection)
    setSubjectSearch('')
    if (selection) void loadPermissions(selection)
    else {
      permissionRequestVersion.current++
      permissionSelection.current = { type: '', id: '' }
      setPermissionItems([])
      setPermissionState('idle')
    }
  }
  async function loadAllowedAuthorities(typeId: string) {
    const requestVersion = ++allowedAuthorityRequestVersion.current
    setAllowedAuthorities([])
    setAuthoritySelection('')
    setAuthoritySearch('')
    if (!typeId) {
      setAllowedAuthorityStatus('idle')
      return
    }
    setAllowedAuthorityStatus('loading')
    try {
      const result = await api.request<unknown>(`/secured-object-types/${encodeURIComponent(typeId)}/authorities`)
      if (requestVersion !== allowedAuthorityRequestVersion.current) return
      const allowedIds = readList(result).flatMap(item => {
        const authority = isRecord(item.authorityId) ? item.authorityId : {}
        const type = String(authority.type ?? '')
        const id = readNumber(authority.value)
        return (type === 'RIGHT' || type === 'ROLE') && id !== undefined ? [`${type}|${id}`] : []
      })
      setAllowedAuthorities(authorities.filter(item => allowedIds.includes(item.value)).map(item => ({ id: item.id, type: item.type, label: item.label })))
      setAllowedAuthorityStatus('ready')
    } catch {
      if (requestVersion !== allowedAuthorityRequestVersion.current) return
      setAllowedAuthorityStatus('error')
    }
  }
  function chooseTarget(selection: string) {
    setTargetSelection(selection)
    setTargetSearch('')
    void loadAllowedAuthorities(splitSelection(selection).type)
  }
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const subject = splitSelection(subjectSelection)
    const authority = splitSelection(authoritySelection)
    const target = splitSelection(targetSelection)
    const selectionVersion = permissionRequestVersion.current
    await run(async () => {
      await api.request('/permissions', 'POST', {
        subject: { type: subject.type, value: Number(subject.id) },
        authority: { type: authority.type, value: Number(authority.id) },
        target: { typeId: target.type, id: Number(target.id) },
      })
      if (selectionVersion !== permissionRequestVersion.current
        || subject.type !== permissionSelection.current.type
        || subject.id !== permissionSelection.current.id) return
      permissionRequestVersion.current++
      setPermissionItems([])
      setPermissionState('idle')
      await loadPermissions(subjectSelection)
    }, 'Berechtigung wurde erteilt.')
  }
  return <section className="panel task-panel"><TaskHeading eyebrow="BERECHTIGUNGEN" title="Berechtigung erteilen" onRefresh={onRefresh} loading={status === 'loading'} /><form className="query-form" onSubmit={event => void submit(event)}>
    <div className="query-layout">
      <div className="query-question"><p className="muted">Wählen Sie eine Person oder Gruppe, eine Berechtigung und das geschützte Objekt. Die Vergabe erfolgt erst über „Berechtigung erteilen“.</p><button type="submit" className="button-primary" disabled={busy || !ready || !subjectSelection || !authoritySelection || !targetSelection}>{busy ? 'Wird gespeichert …' : 'Berechtigung erteilen'}</button></div>
      <div className="query-inputs" aria-label="Angaben zur Berechtigung">
        {status === 'error' ? <LoadError onRetry={onRefresh} /> : status === 'loading' ? <Loading /> : <>
          {subjects.length === 0 && <p className="inline-empty">Legen Sie zuerst einen Benutzer oder eine Gruppe an.</p>}
          {targets.length === 0 && <p className="inline-empty">Der Katalog enthält keine auswählbaren abgesicherten Objekte.</p>}
          <div className="query-input-group"><SelectField label="Benutzer oder Gruppe" listLabel="Benutzer oder Gruppe Treffer" name="subjectId" items={subjects.map(item => ({ id: item.id, type: item.type, label: item.label }))} disabled={!ready} required value={subjectSelection} onValueChange={choosePermissionSubject} query={subjectSearch} onQueryChange={setSubjectSearch} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>
          <div className="query-input-group"><SelectField label="Abgesichertes Objekt" listLabel="Abgesichertes Objekt Treffer" name="targetId" items={targets.map(item => ({ id: item.id, type: item.type, label: item.label }))} disabled={!ready} required value={targetSelection} onValueChange={chooseTarget} query={targetSearch} onQueryChange={value => { setTargetSearch(value); setTargetSelection(''); void loadAllowedAuthorities('') }} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>
          {!targetSelection && <p className="field-help">Wählen Sie zuerst ein abgesichertes Objekt aus. Die passenden Rechte und Rollen erscheinen anschließend hier.</p>}
          {targetSelection && allowedAuthorityStatus === 'loading' && <Loading label="Zulässige Rechte und Rollen werden geladen …" />}
          {targetSelection && allowedAuthorityStatus === 'error' && <p className="alert error" role="alert">Die für diesen Objekttyp zulässigen Rechte und Rollen konnten nicht geladen werden. Wählen Sie das Objekt erneut aus.</p>}
          {targetSelection && allowedAuthorityStatus === 'ready' && allowedAuthorities.length === 0 && <p className="inline-empty">Für diesen Objekttyp sind keine Rechte oder Rollen zur Vergabe freigegeben.</p>}
          {targetSelection && allowedAuthorityStatus === 'ready' && allowedAuthorities.length > 0 && <div className="query-input-group"><SelectField label="Recht oder Rolle" listLabel="Recht oder Rolle Treffer" name="authorityId" items={allowedAuthorities} disabled={!ready} required value={authoritySelection} onValueChange={setAuthoritySelection} query={authoritySearch} onQueryChange={value => { setAuthoritySearch(value); setAuthoritySelection('') }} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>}
        </>}
      </div>
    </div>
  </form><section className="subtask"><h3>Berechtigungen für einen Benutzer oder eine Gruppe</h3>
      {permissionState === 'idle' && <p className="muted">Wählen Sie oben eine Person oder Gruppe aus, um ihre vergebenen Berechtigungen anzusehen.</p>}
      {permissionState === 'loading' && <Loading label="Berechtigungen werden geladen …" />}
      {permissionState === 'error' && <p className="alert error" role="alert">Berechtigungen konnten nicht geladen werden. Wählen Sie die Person oder Gruppe erneut aus.</p>}
      {permissionState === 'ready' && (permissionItems.length === 0 ? <p className="inline-empty">Für diese Auswahl sind keine Berechtigungen vorhanden.</p> : <PermissionList items={permissionItems} references={references} onDelete={async item => { const id = readNumber(item.id); const label = describePermission(item, references); if (id === undefined || !window.confirm(`Die Berechtigung „${label}“ wird entfernt. Möchten Sie fortfahren?`)) return; const removed = await run(async () => { await api.request(`/permissions/${id}`, 'DELETE') }, 'Berechtigung wurde entfernt.'); if (removed) await loadPermissions(subjectSelection) }} busy={busy} />)}
    </section>
  </section>
}

type QueryKind = 'check' | 'one' | 'direct' | 'effective' | 'objects' | 'users'
const queryKinds: { id: QueryKind; label: string; needs: ('subject' | 'authority' | 'target')[] }[] = [
  { id: 'check', label: 'Ist der Zugriff erlaubt?', needs: ['subject', 'authority', 'target'] },
  { id: 'one', label: 'Besteht diese Berechtigung für das Ziel?', needs: ['subject', 'authority', 'target'] },
  { id: 'direct', label: 'Welche direkten Berechtigungen hat der Benutzer oder die Gruppe?', needs: ['subject'] },
  { id: 'effective', label: 'Welche wirksamen Berechtigungen hat der Benutzer oder die Gruppe?', needs: ['subject'] },
  { id: 'objects', label: 'Für welche Demo-Objekte ist der Zugriff erlaubt?', needs: ['subject', 'authority'] },
  { id: 'users', label: 'Welche Benutzer haben dieses Recht für das Ziel?', needs: ['authority', 'target'] },
]
function QueryTask({ api, references, status, busy, run, onRefresh }: TaskProps) {
  const [operation, setOperation] = useState<QueryKind>('check')
  const [subjectSelection, setSubjectSelection] = useState('')
  const [authoritySelection, setAuthoritySelection] = useState('')
  const [targetId, setTargetId] = useState('')
  const [subjectSearch, setSubjectSearch] = useState('')
  const [authoritySearch, setAuthoritySearch] = useState('')
  const [targetSearch, setTargetSearch] = useState('')
  const [allowedAuthorities, setAllowedAuthorities] = useState<EntityOption[]>([])
  const [allowedAuthorityStatus, setAllowedAuthorityStatus] = useState<Status>('idle')
  const allowedAuthorityRequestVersion = useRef(0)
  const [answer, setAnswer] = useState<unknown>(null)
  const [hasAnswer, setHasAnswer] = useState(false)
  const answerRequestVersion = useRef(0)
  function invalidateAnswer() {
    answerRequestVersion.current++
    setHasAnswer(false)
  }
  useEffect(() => { invalidateAnswer() }, [references.users, references.groups, references.rights, references.roles, references.objects])
  const definition = queryKinds.find(item => item.id === operation)!
  const subjects = [...optionsFor('users', references.users), ...optionsFor('groups', references.groups)].map(item => ({ ...item, value: `${item.type}|${item.id}`, label: `${item.label} (${item.type === 'USER' ? 'Benutzer' : 'Gruppe'})` }))
  const authorities = [...optionsFor('rights', references.rights), ...optionsFor('roles', references.roles)].map(item => ({ ...item, value: `${item.type}|${item.id}`, label: `${item.label} (${item.type === 'RIGHT' ? 'Recht' : 'Rolle'})` }))
  const needsTarget = definition.needs.includes('target')
  const targetAuthorities = needsTarget ? allowedAuthorities : authorities
  const ready = status === 'ready'
    && (!definition.needs.includes('subject') || subjects.length > 0)
    && (!definition.needs.includes('authority') || targetAuthorities.length > 0)
    && (!needsTarget || references.objects.length > 0)
    && (!needsTarget || allowedAuthorityStatus === 'ready')
  async function loadAllowedAuthorities(typeId: string) {
    const requestVersion = ++allowedAuthorityRequestVersion.current
    setAllowedAuthorities([])
    setAuthoritySelection('')
    setAuthoritySearch('')
    if (!typeId) {
      setAllowedAuthorityStatus('idle')
      return
    }
    setAllowedAuthorityStatus('loading')
    try {
      const result = await api.request<unknown>(`/secured-object-types/${encodeURIComponent(typeId)}/authorities`)
      if (requestVersion !== allowedAuthorityRequestVersion.current) return
      const allowedValues = new Set(readList(result).flatMap(item => {
        const authority = isRecord(item.authorityId) ? item.authorityId : {}
        const type = String(authority.type ?? '')
        const id = readNumber(authority.value)
        return (type === 'RIGHT' || type === 'ROLE') && id !== undefined ? [`${type}|${id}`] : []
      }))
      setAllowedAuthorities(authorities.filter(item => allowedValues.has(item.value)).map(item => ({ id: item.id, type: item.type, label: item.label })))
      setAllowedAuthorityStatus('ready')
    } catch {
      if (requestVersion !== allowedAuthorityRequestVersion.current) return
      setAllowedAuthorityStatus('error')
    }
  }
  function chooseTarget(selection: string) {
    setTargetId(selection)
    setTargetSearch('')
    invalidateAnswer()
    void loadAllowedAuthorities(splitSelection(selection).type)
  }
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const subject = splitSelection(subjectSelection)
    const authority = splitSelection(authoritySelection)
    const targetSelection = splitSelection(targetId)
    const target = references.objects.find(item => item.typeId === targetSelection.type && String(item.id) === targetSelection.id)
    const query = new URLSearchParams({ subjectType: subject.type, subjectId: subject.id, authorityType: authority.type, authorityId: authority.id, targetTypeId: target?.typeId ?? '', targetId: targetSelection.id })
    const route = operation === 'direct' || operation === 'effective'
      ? `/permissions${operation === 'effective' ? '/effective' : ''}?${new URLSearchParams({ subjectType: subject.type, subjectId: subject.id })}`
      : operation === 'objects' ? `/permitted-secured-objects?${query}&objectType=all`
        : operation === 'users' ? `/users-with-authority?${new URLSearchParams({ authorityType: authority.type, authorityId: authority.id, targetTypeId: target?.typeId ?? '', targetId: targetSelection.id })}`
          : `/permissions/${operation}?${query}`
    const requestVersion = ++answerRequestVersion.current
    const succeeded = await run(async () => {
      const result = await api.request<unknown>(route)
      if (requestVersion === answerRequestVersion.current) { setAnswer(result); setHasAnswer(true) }
    })
    if (!succeeded && requestVersion === answerRequestVersion.current) setHasAnswer(false)
  }
  return <section className="panel task-panel"><TaskHeading eyebrow="ZUGRIFFSPRÜFUNG" title="Zugriff abfragen" onRefresh={onRefresh} loading={status === 'loading'} /><form className="query-form" onSubmit={event => void submit(event)}>
    <div className="query-layout">
      <div className="query-question"><OptionGroup label="Fragestellung" name="queryKind" value={operation} onChange={value => { setOperation(value as QueryKind); invalidateAnswer() }} options={queryKinds.map(item => ({ value: item.id, label: item.label }))} stacked /><button className="button-primary" disabled={busy || !ready}>{busy ? 'Abfrage läuft …' : 'Abfrage ausführen'}</button></div>
      <div className="query-inputs" aria-label="Benötigte Angaben">
        {definition.needs.includes('subject') && <div className="query-input-group"><SelectField label="Benutzer oder Gruppe" listLabel="Benutzer oder Gruppe Treffer" name="subjectId" items={subjects.map(item => ({ id: item.id, type: item.type, label: item.label }))} disabled={!ready} required value={subjectSelection} onValueChange={value => { setSubjectSelection(value); invalidateAnswer() }} query={subjectSearch} onQueryChange={value => { setSubjectSearch(value); setSubjectSelection(''); invalidateAnswer() }} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>}
        {definition.needs.includes('authority') && (!needsTarget || allowedAuthorityStatus === 'ready' && allowedAuthorities.length > 0) && <div className="query-input-group"><SelectField label="Recht oder Rolle" listLabel="Recht oder Rolle Treffer" name="authorityId" items={targetAuthorities.map(item => ({ id: item.id, type: item.type, label: item.label }))} disabled={!ready} required value={authoritySelection} onValueChange={value => { setAuthoritySelection(value); invalidateAnswer() }} query={authoritySearch} onQueryChange={value => { setAuthoritySearch(value); setAuthoritySelection(''); invalidateAnswer() }} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>}
        {needsTarget && <div className="query-input-group"><SelectField label="Abgesichertes Objekt" listLabel="Abgesichertes Objekt Treffer" name="targetId" items={references.objects.map(item => ({ id: item.id, label: `${item.label} (${item.typeId === 'demo.document' ? 'Dokument' : 'Systemobjekt'})`, type: item.typeId }))} disabled={status !== 'ready' || references.objects.length === 0} required value={targetId} onValueChange={chooseTarget} query={targetSearch} onQueryChange={value => { setTargetSearch(value); setTargetId(''); invalidateAnswer(); void loadAllowedAuthorities('') }} searchable listMode optionValue={item => `${item.type}|${item.id}`} />
          {targetId && allowedAuthorityStatus === 'loading' && <Loading label="Zulässige Rechte und Rollen werden geladen …" />}
          {targetId && allowedAuthorityStatus === 'error' && <p className="alert error" role="alert">Die für diesen Objekttyp zulässigen Rechte und Rollen konnten nicht geladen werden. Wählen Sie das Objekt erneut aus.</p>}
          {targetId && allowedAuthorityStatus === 'ready' && allowedAuthorities.length === 0 && <p className="inline-empty">Für diesen Objekttyp sind keine Rechte oder Rollen zur Abfrage freigegeben.</p>}
          {!targetId && <p className="field-help">Wählen Sie zuerst ein abgesichertes Objekt aus. Die passenden Rechte und Rollen erscheinen anschließend hier.</p>}
        </div>}
        {status === 'error' ? <LoadError onRetry={onRefresh} /> : status === 'loading' ? <Loading /> : null}
        {status === 'ready' && !ready && (!needsTarget || !targetId || allowedAuthorityStatus === 'ready' && allowedAuthorities.length > 0) && <p className="field-help">Für diese Fragestellung fehlen noch passende Referenzen.</p>}
      </div>
    </div>
  </form>{hasAnswer && <QueryResult operation={operation} answer={answer} references={references} />}</section>
}

function QueryResult({ operation, answer, references }: { operation: QueryKind; answer: unknown; references: ReferenceData }) {
  if (operation === 'check') {
    const allowed = Boolean((answer as { allowed?: boolean } | null)?.allowed)
    return <div className={`result decision ${allowed ? 'allowed' : 'denied'}`} role="status"><strong>{allowed ? 'Zugriff erlaubt' : 'Zugriff nicht erlaubt'}</strong></div>
  }
  let items = asEntityList(answer)
  if (operation === 'one' && answer && typeof answer === 'object' && 'permission' in answer) {
    const permission = (answer as { permission: Entity | null }).permission
    items = permission ? [permission] : []
  }
  if (!Array.isArray(answer) && !(answer && typeof answer === 'object' && 'permission' in answer)) return <p className="alert error" role="status">Es liegt kein darstellbares Ergebnis vor.</p>
  return <section className="result" aria-live="polite"><h3>Abfrageergebnis</h3>{items.length === 0 ? <p className="inline-empty">Keine passenden Einträge gefunden.</p> : <ul className="result-list" aria-label="Abfrageergebnisse">{items.map((item, index) => <li key={`${readNumber(item.id) ?? index}-${index}`}>{resultLabel(operation, item, references)}</li>)}</ul>}</section>
}

function ObjectTask({ api, references, status, busy, run, onRefresh }: TaskProps) {
  const [selectedId, setSelectedId] = useState('')
  const selected = references.objects.find(item => String(item.id) === selectedId)
  async function act(action: 'register' | 'unregister') {
    if (!selected) return
    if (action === 'unregister' && !window.confirm(`Sie versuchen, „${selected.label}“ abzumelden. Es wird nicht angenommen, dass das Objekt derzeit registriert ist. Fortfahren?`)) return
    await run(async () => {
      try {
        if (action === 'register') await api.request('/secured-objects', 'POST', { id: selected.id, typeId: selected.typeId })
        else await api.request(`/secured-objects/${encodeURIComponent(selected.typeId)}/${selected.id}`, 'DELETE')
      } catch (reason) {
        if (action === 'unregister' && reason instanceof ApiError && reason.code === 'NOT_FOUND') throw new Error('Das Objekt wurde nicht gefunden oder kann nicht abgemeldet werden.')
        throw reason
      }
    }, action === 'register' ? 'Objektregistrierung wurde ausgeführt.' : 'Abmeldeversuch wurde ausgeführt.')
  }
  return <section className="panel task-panel"><TaskHeading eyebrow="DEMO-OBJEKTE" title="Einzelaktion ausführen" onRefresh={onRefresh} loading={status === 'loading'} /><p className="muted">Der Katalog zeigt mögliche Objekte, nicht ihren aktuellen Registrierungsstatus.</p>{status === 'error' ? <LoadError onRetry={onRefresh} /> : status === 'loading' ? <Loading /> : references.objects.length === 0 ? <p className="inline-empty">Der Katalog enthält keine auswählbaren Demo-Objekte.</p> : <><label>Demo-Objekt<select value={selectedId} onChange={event => setSelectedId(event.target.value)}><option value="">Demo-Objekt auswählen</option>{references.objects.map(item => <option key={`${item.typeId}-${item.id}`} value={item.id}>{item.label}</option>)}</select></label><div className="action-row object-actions"><button className="button-primary" onClick={() => void act('register')} disabled={busy || !selected}>{busy ? 'Aktion läuft …' : 'Objekt registrieren'}</button><button className="button-secondary" onClick={() => void act('unregister')} disabled={busy || !selected}>Abmeldeversuch starten</button></div></>}</section>
}

function PermissionList({ items, references, onDelete, busy }: { items: Entity[]; references: ReferenceData; onDelete: (item: Entity) => void | Promise<void>; busy: boolean }) {
  return <ul className="record-list">{items.map((item, index) => <li className="record-card" key={readNumber(item.id) ?? index}><div><strong>{describePermission(item, references)}</strong><p className="record-description">Berechtigung für Demo-Ziel</p></div><button className="text-danger" onClick={() => onDelete(item)} disabled={busy}>Berechtigung entfernen</button></li>)}</ul>
}

function SelectField({ label, listLabel = label, name, items, disabled = false, required = false, value, onValueChange, query, onQueryChange, searchable = false, listMode = false, optionValue }: { label: string; listLabel?: string; name?: string; items: EntityOption[]; disabled?: boolean; required?: boolean; value?: string; onValueChange?: (value: string) => void; query?: string; onQueryChange?: (value: string) => void; searchable?: boolean; listMode?: boolean; optionValue?: (item: EntityOption) => string }) {
  const [localQuery, setLocalQuery] = useState('')
  const [invalid, setInvalid] = useState(false)
  const large = items.length > 5
  const showSearch = searchable || large
  const searchValue = query ?? localQuery
  const setSearchValue = (value: string) => { if (!onQueryChange) setLocalQuery(value); onQueryChange?.(value) }
  const filtered = showSearch ? items.filter(item => item.label.toLocaleLowerCase().includes(searchValue.toLocaleLowerCase())) : items
  const valueFor = (item: EntityOption) => optionValue?.(item) ?? String(item.id)
  return <div className={showSearch ? 'field-wrap searchable-field' : 'field-wrap'}>{showSearch && <label>{label}<input type="search" value={searchValue} onChange={event => setSearchValue(event.target.value)} placeholder="Suchen …" disabled={disabled} /></label>}{listMode ? <select aria-label={listLabel} className="option-list" size={Math.max(2, Math.min(5, filtered.length || 2))} name={name} value={value} onInvalid={() => setInvalid(true)} onChange={event => { setInvalid(false); onValueChange?.(event.target.value) }} required={required} disabled={disabled} aria-invalid={invalid} aria-describedby={invalid ? `${name ?? label}-selection-error` : undefined}><option value="" hidden>{items.length ? `${label} auswählen` : 'Keine Auswahl verfügbar'}</option>{filtered.map(item => <option key={`${item.type}-${item.id}`} value={valueFor(item)}>{item.label}</option>)}</select> : <label>{label}<select name={name} value={value} onInvalid={() => setInvalid(true)} onChange={event => { setInvalid(false); onValueChange?.(event.target.value) }} required={required} disabled={disabled} aria-invalid={invalid} aria-describedby={invalid ? `${name ?? label}-selection-error` : undefined}><option value="">{items.length ? `${label} auswählen` : 'Keine Auswahl verfügbar'}</option>{filtered.map(item => <option key={`${item.type}-${item.id}`} value={valueFor(item)}>{item.label}</option>)}</select></label>}{invalid && <span id={`${name ?? label}-selection-error`} className="field-error" role="alert">Bitte wählen Sie {label.toLocaleLowerCase()} aus.</span>}{showSearch && filtered.length === 0 && <span className="field-help">Keine passenden Einträge gefunden.</span>}</div>
}

function OptionGroup({ label, name, value, onChange, options, stacked = false, ariaLabel }: { label?: string; name: string; value: string; onChange: (value: string) => void; options: { value: string; label: string }[]; stacked?: boolean; ariaLabel?: string }) {
  return <fieldset className={stacked ? 'option-group query-kind-options' : 'option-group'} aria-label={ariaLabel}>{label && <legend>{label}</legend>}<div className="option-row">{options.map(option => <label className={value === option.value ? 'option-choice selected' : 'option-choice'} key={option.value}><input type="radio" name={name} value={option.value} checked={value === option.value} onChange={() => onChange(option.value)} /><span>{option.label}</span></label>)}</div></fieldset>
}

function Field({ label, name, type = 'text', required = false, minLength, maxLength, autoComplete, help, error }: { label: string; name: string; type?: string; required?: boolean; minLength?: number; maxLength?: number; autoComplete?: string; help?: string; error?: string }) {
  const errorId = `${name}-error`
  const helpId = `${name}-help`
  return <label>{label}{required && <span className="required"> · Pflichtfeld</span>}<input name={name} type={type} required={required} minLength={minLength} maxLength={maxLength} autoComplete={autoComplete} aria-invalid={Boolean(error)} aria-describedby={[help ? helpId : '', error ? errorId : ''].filter(Boolean).join(' ') || undefined} />{help && <span id={helpId} className="field-help">{help}</span>}{error && <span id={errorId} className="field-error" role="alert">{error}</span>}</label>
}

function ConfirmDialog({ title, description, confirmLabel, busy, onCancel, onConfirm }: { title: string; description: string; confirmLabel: string; busy: boolean; onCancel: () => void; onConfirm: () => void }) {
  const dialogRef = useRef<HTMLElement>(null)
  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    const firstAvailableButton = dialog.querySelector<HTMLElement>('button:not(:disabled)')
    if (busy || !firstAvailableButton) dialog.focus()
    else firstAvailableButton.focus()
  }, [busy])
  useEffect(() => {
    function handleKey(event: KeyboardEvent) {
      if (event.key === 'Escape' && !busy) onCancel()
      if (event.key !== 'Tab' || !dialogRef.current) return
      const elements = Array.from(dialogRef.current.querySelectorAll<HTMLElement>('button:not(:disabled)'))
       if (elements.length === 0) { event.preventDefault(); dialogRef.current.focus(); return }
       const first = elements[0], last = elements[elements.length - 1]
       if (!dialogRef.current.contains(document.activeElement)) { event.preventDefault(); (event.shiftKey ? last : first).focus() }
       else if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus() }
       else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus() }
    }
    document.addEventListener('keydown', handleKey)
    return () => document.removeEventListener('keydown', handleKey)
  }, [busy, onCancel])
  return <div className="dialog-backdrop"><section className="dialog" role="dialog" aria-modal="true" aria-labelledby="confirm-title" aria-describedby="confirm-description" aria-busy={busy} tabIndex={-1} ref={dialogRef}><p className="eyebrow">BESTÄTIGUNG ERFORDERLICH</p><h2 id="confirm-title">{title}</h2><p id="confirm-description">{description}</p><div className="dialog-actions"><button className="button-secondary" onClick={onCancel} disabled={busy}>Abbrechen</button><button className="button-danger" onClick={onConfirm} disabled={busy}>{confirmLabel}</button></div></section></div>
}

type TaskProps = { api: Api; references: ReferenceData; status: Status; busy: boolean; run: (action: () => Promise<void>, success?: string) => Promise<boolean>; onRefresh: () => void }
function TaskHeading({ eyebrow, title, onRefresh, loading }: { eyebrow: string; title: string; onRefresh: () => void; loading: boolean }) { return <div className="section-heading"><div><p className="eyebrow">{eyebrow}</p><h2>{title}</h2></div><button className="button-quiet" onClick={onRefresh} disabled={loading}>Daten aktualisieren</button></div> }
function ListState({ status, count, onRetry }: { status: Status; count: number; onRetry: () => void }) { if (status === 'loading' || status === 'idle') return <Loading label="Einträge werden geladen …" />; if (status === 'error') return <LoadError onRetry={onRetry} />; if (count === 0) return <p className="inline-empty">Noch keine Einträge vorhanden. Sie können einen neuen Datensatz anlegen.</p>; return null }
function Loading({ label = 'Daten werden geladen …' }: { label?: string }) { return <p className="loading" role="status" aria-live="polite">{label}</p> }
function LoadError({ onRetry }: { onRetry: () => void }) { return <div className="load-error"><p role="alert">Die Daten konnten nicht geladen werden.</p><button className="button-secondary" onClick={onRetry}>Erneut versuchen</button></div> }
function Feedback({ kind, children }: { kind: 'error' | 'success'; children: ReactNode }) { return <p className={`alert ${kind}`} role={kind === 'error' ? 'alert' : 'status'}>{children}</p> }
function Notice() { return <div className="notice"><span className="notice-icon" aria-hidden="true">i</span><p><strong>Lokale Sicherheitsdemo · Änderungen werden nicht dauerhaft gespeichert.</strong> Entscheidungen und Daten werden lokal verwaltet. Beim Beenden oder Zurücksetzen gehen alle Änderungen verloren. Nicht für echte oder vertrauliche Daten verwenden.</p></div> }

function asEntityList(value: unknown): Entity[] { return readList(value) as Entity[] }
function isCurrentRecordLoad(version: number, kind: RecordKind, currentVersion: number, context: { section: Section; recordKind: RecordKind }): boolean {
  return version === currentVersion && context.section === 'records' && context.recordKind === kind
}
function readList(value: unknown): Record<string, unknown>[] { if (Array.isArray(value)) return value.filter(isRecord); if (isRecord(value) && Array.isArray(value.items)) return value.items.filter(isRecord); return value && isRecord(value) ? [value] : [] }
function isRecord(value: unknown): value is Record<string, unknown> { return Boolean(value && typeof value === 'object') }
function readNumber(value: unknown): number | undefined { if (typeof value === 'number' && Number.isFinite(value)) return value; if (isRecord(value) && typeof value.value === 'number') return value.value; return undefined }
function splitSelection(selection: string): { type: string; id: string } { const separator = selection.indexOf('|'); return separator < 0 ? { type: '', id: '' } : { type: selection.slice(0, separator), id: selection.slice(separator + 1) } }
function entityName(kind: string, item: Entity): string { return String(item.name ?? item.username ?? item.label ?? (kind === 'objects' ? 'Demo-Objekt' : 'Unbenannter Eintrag')) }
function singularRecordName(kind: RecordKind): string { return kind === 'users' ? 'Benutzer' : kind === 'groups' ? 'Gruppe' : kind === 'rights' ? 'Recht' : 'Rolle' }
function entityLabel(kind: string, item: Entity): string { return `${recordKinds.find(entry => entry.id === kind) ? singularRecordName(kind as RecordKind) : 'Eintrag'}: ${entityName(kind, item)}` }
function recordDescription(kind: RecordKind, item: Entity): string {
  if (kind === 'groups' && Array.isArray(item.members)) return `${item.members.length} Mitglieder`
  if (kind === 'roles' && Array.isArray(item.containedRights)) return `${item.containedRights.length} enthaltene Rechte oder Rollen`
  return kind === 'users' ? 'Benutzerkonto' : kind === 'rights' ? 'Zugriffsrecht' : ''
}
function optionsFor(kind: RecordKind, items: Entity[]): EntityOption[] { return items.flatMap(item => { const id = readNumber(item.id); const label = entityName(kind, item); return id === undefined || label === 'Unbenannter Eintrag' ? [] : [{ id, type: kind === 'users' ? 'USER' : kind === 'groups' ? 'GROUP' : kind === 'rights' ? 'RIGHT' : 'ROLE', label }] }) }
function optionLabel(items: Entity[], value: string, kind: string): string { const found = optionsFor(kind as RecordKind, items).find(item => String(item.id) === value); return found?.label ?? 'ausgewählter Eintrag' }
function describePermission(item: Entity, refs: ReferenceData): string {
  const subject = isRecord(item.subjectId) ? item.subjectId : {}
  const authority = isRecord(item.authorityId) ? item.authorityId : {}
  const target = isRecord(item.target) ? item.target : {}
  const subjectName = lookupReference(refs, String(subject.type ?? ''), readNumber(subject.value))
  const authorityName = lookupReference(refs, String(authority.type ?? ''), readNumber(authority.value))
  const objectId = isRecord(target.id) ? readNumber(target.id.id) : readNumber(target.id)
  const objectTypeId = isRecord(target.id) && typeof target.id.typeId === 'string'
    ? target.id.typeId
    : typeof target.typeId === 'string' ? target.typeId : undefined
  const objectName = refs.objects.find(object => object.id === objectId && (!objectTypeId || object.typeId === objectTypeId))?.label ?? 'Abgesichertes Objekt'
  return `${subjectName} · ${authorityName} · ${objectName}`
}
function lookupReference(refs: ReferenceData, type: string, id?: number): string {
  const kind: Record<string, RecordKind> = { USER: 'users', GROUP: 'groups', RIGHT: 'rights', ROLE: 'roles' }
  const selectedKind = kind[type]
  if (!selectedKind || id === undefined) return 'Nicht auflösbare Referenz'
  return optionsFor(selectedKind, refs[selectedKind]).find(item => item.id === id)?.label ?? 'Nicht auflösbare Referenz'
}
function resultLabel(operation: QueryKind, item: Entity, refs: ReferenceData): string {
  if (operation === 'users') return entityName('users', item)
  if (operation === 'one') return describePermission(item, refs)
  if (operation === 'objects') {
    const rawId: unknown = item.id
    const securedId = isRecord(rawId) ? rawId : {}
    const id = readNumber(securedId.id)
    const typeId = typeof securedId.typeId === 'string' ? securedId.typeId : undefined
    return refs.objects.find(object => object.id === id && (!typeId || object.typeId === typeId))?.label ?? 'Abgesichertes Objekt'
  }
  if (isRecord(item.subjectId) || isRecord(item.authorityId)) return describePermission(item, refs)
  return String(item.name ?? item.username ?? item.label ?? 'Eintrag ohne lesbare Bezeichnung')
}
function friendlyError(reason: unknown): string {
  if (reason instanceof ApiError) {
    if (reason.code === 'LOGIN_FAILED') return 'Anmeldung fehlgeschlagen. Bitte prüfen Sie Benutzername und Passwort.'
    if (reason.code === 'NOT_FOUND') return 'Der ausgewählte Eintrag wurde nicht gefunden oder kann mit dieser Aktion nicht bearbeitet werden.'
    if (reason.code === 'VALIDATION_FAILED') return 'Angaben konnten nicht übernommen werden. Bitte prüfen Sie Ihre Auswahl.'
    if (reason.code === 'ACCESS_DENIED') return 'Sie sind angemeldet, haben für diese Änderung aber keine ausreichende Berechtigung.'
    if (reason.code === 'CONFLICT') return 'Die Bibliothek hat die Änderung abgelehnt. Bitte prüfen Sie den aktuellen Zustand und versuchen Sie es erneut.'
    if (reason.code === 'REQUEST_REJECTED') return 'Die Anfrage wurde abgelehnt. Bitte laden Sie die Ansicht neu und versuchen Sie es erneut.'
    if (reason.code === 'PASSWORD_CHANGE_REQUIRED') return 'Bitte ändern Sie zuerst Ihr Passwort.'
    if (reason.code === 'INTERNAL_ERROR') return 'Der Server konnte die Anfrage nicht abschließen. Bitte versuchen Sie es erneut; falls der Fehler bleibt, wenden Sie sich an die lokale Betreuung.'
    return 'Die Anfrage konnte nicht verarbeitet werden. Bitte prüfen Sie Ihre Auswahl und versuchen Sie es erneut.'
  }
  return reason instanceof Error ? reason.message : 'Die Anfrage ist fehlgeschlagen.'
}
function isPasswordChangeRequired(reason: unknown): boolean { return reason instanceof ApiError && reason.code === 'PASSWORD_CHANGE_REQUIRED' }
