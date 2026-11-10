import { FormEvent, KeyboardEvent as ReactKeyboardEvent, ReactNode, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Api, ApiError, Login } from './api'

type Section = 'masterdata' | 'group-members' | 'role-contents' | 'permissions' | 'queries' | 'objects' | 'administration' | 'history'
type RecordKind = 'users' | 'groups' | 'rights' | 'roles'
type AppLocation = { section: Section; recordKind: RecordKind }
type Entity = Record<string, unknown> & { id?: number | { value: number }; name?: string; username?: string; label?: string }
type EntityOption = { id: number; label: string; type: string }
type CatalogItem = { id: number; typeId: string; label: string }
type ReferenceData = { users: Entity[]; groups: Entity[]; rights: Entity[]; roles: Entity[]; objects: CatalogItem[] }
type Status = 'idle' | 'loading' | 'ready' | 'error'

const navigation: { id: Section; title: string; description?: string }[] = [
  { id: 'masterdata', title: 'Stammdaten' },
  { id: 'group-members', title: 'Gruppenmitglieder', description: 'Mitglieder von Gruppen ansehen und verwalten.' },
  { id: 'role-contents', title: 'Rolleninhalte', description: 'Rechte und Rollen innerhalb von Rollen ansehen und verwalten.' },
  { id: 'permissions', title: 'Berechtigungen', description: 'Zugriffsrechte vergeben und für Benutzer oder Gruppen ansehen.' },
  { id: 'queries', title: 'Zugriffe prüfen', description: 'Eine Zugriffsfrage stellen und das Ergebnis nachvollziehen.' },
  { id: 'objects', title: 'Demo-Objekte', description: 'Objekte aus dem verfügbaren Katalog registrieren oder abmelden.' },
  { id: 'administration', title: 'Administration', description: 'Den lokalen Demo-Zustand und alle Sitzungen verwalten.' },
  { id: 'history', title: 'Änderungshistorie' },
]
const recordKinds: { id: RecordKind; title: string; endpoint: string }[] = [
  { id: 'users', title: 'Benutzer', endpoint: '/users' }, { id: 'groups', title: 'Gruppen', endpoint: '/groups' },
  { id: 'rights', title: 'Rechte', endpoint: '/rights' }, { id: 'roles', title: 'Rollen', endpoint: '/roles' },
]
const emptyReferences: ReferenceData = { users: [], groups: [], rights: [], roles: [], objects: [] }
const defaultLocation: AppLocation = { section: 'masterdata', recordKind: 'users' }
const legacySections = new Map<string, Section>([['records', 'masterdata'], ['relationships', 'group-members']])

export function App() {
  const api = useMemo(() => new Api(), [])
  const [login, setLogin] = useState<Login | null>(null)
  const [initialLocation] = useState<AppLocation>(() => locationFromHash(window.location.hash, defaultLocation.recordKind) ?? defaultLocation)
  const [section, setSection] = useState<Section>(initialLocation.section)
  const [recordKind, setRecordKind] = useState<RecordKind>(initialLocation.recordKind)
  const [records, setRecords] = useState<Entity[]>([])
  const [recordStatus, setRecordStatus] = useState<Status>('idle')
  const [recordCounts, setRecordCounts] = useState<Partial<Record<RecordKind, number>>>({})
  const [references, setReferences] = useState<ReferenceData>(emptyReferences)
  const [referenceStatus, setReferenceStatus] = useState<Status>('idle')
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [relationshipMutationError, setRelationshipMutationError] = useState('')
  const [passwordRequired, setPasswordRequired] = useState(false)
  const [busy, setBusy] = useState(false)
  const [resetOpen, setResetOpen] = useState(false)
  const [resetBusy, setResetBusy] = useState(false)
  const mutationLock = useRef(false)
  const resetLock = useRef(false)
  const [deleteTarget, setDeleteTarget] = useState<{ item: Entity; label: string; kind: RecordKind } | null>(null)
  const [focusReturn, setFocusReturn] = useState<HTMLElement | null>(null)
  const recordLoadVersion = useRef(0)
  const recordCountLoadVersion = useRef(0)
  const recordCountsRef = useRef<Partial<Record<RecordKind, number>>>({})
  const recordContext = useRef({ section, recordKind })
  const pendingLoginFocus = useRef<'main' | 'password' | null>(null)
  const mainHeadingRef = useRef<HTMLHeadingElement>(null)
  const passwordHeadingRef = useRef<HTMLHeadingElement>(null)
  const referenceLoadVersion = useRef(0)
  const [recordFormDirty, setRecordFormDirty] = useState(false)
  useEffect(() => { setRelationshipMutationError('') }, [section])
  useEffect(() => {
    const legacyHead = window.location.hash.replace(/^#/, '').split('/')[0]
    if (legacySections.has(legacyHead)) window.history.replaceState(null, '', `#${addressFor(initialLocation)}`)
  }, [initialLocation])

  const run = useCallback(async (action: () => Promise<void>, success?: string, onError?: (description: string) => void): Promise<boolean> => {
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
      const description = friendlyError(reason)
      if (onError) onError(description)
      else setError(description)
      return false
    } finally {
      mutationLock.current = false
      setBusy(false)
    }
  }, [])

  function updateRecordCount(kind: RecordKind, count: number | undefined) {
    recordCountsRef.current = { ...recordCountsRef.current, [kind]: count }
    setRecordCounts(recordCountsRef.current)
  }

  const loadRecords = useCallback(async (kind: RecordKind) => {
    if (recordContext.current.section !== 'masterdata' || recordContext.current.recordKind !== kind) return
    const requestVersion = ++recordLoadVersion.current
    setRecordStatus('loading')
    try {
      const result = await api.request<unknown>(recordKinds.find(item => item.id === kind)!.endpoint)
      if (!isCurrentRecordLoad(requestVersion, kind, recordLoadVersion.current, recordContext.current)) return
      const loadedRecords = asEntityList(result)
      setRecords(loadedRecords)
      updateRecordCount(kind, loadedRecords.length)
      setRecordStatus('ready')
    } catch (reason) {
      if (!isCurrentRecordLoad(requestVersion, kind, recordLoadVersion.current, recordContext.current)) return
      setRecordStatus('error')
      throw reason
    }
  }, [api])

  const loadRecordCounts = useCallback(async (activeKind: RecordKind, force = false) => {
    const kindsToLoad = recordKinds.filter(item => item.id !== activeKind
      && (force || recordCountsRef.current[item.id] === undefined))
    if (kindsToLoad.length === 0) return
    const requestVersion = ++recordCountLoadVersion.current
    const results = await Promise.allSettled(kindsToLoad.map(async item => ({
      kind: item.id,
      records: asEntityList(await api.request<unknown>(item.endpoint)),
    })))
    if (requestVersion !== recordCountLoadVersion.current || recordContext.current.section !== 'masterdata' || recordContext.current.recordKind !== activeKind) return
    results.forEach((result, index) => {
      if (result.status === 'fulfilled') updateRecordCount(result.value.kind, result.value.records.length)
      else updateRecordCount(kindsToLoad[index].id, undefined)
    })
  }, [api])

  const loadReferences = useCallback(async () => {
    const requestVersion = ++referenceLoadVersion.current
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
      if (requestVersion !== referenceLoadVersion.current) return
      setReferences({ users: asEntityList(users), groups: asEntityList(groups), rights: asEntityList(rights), roles: asEntityList(roles), objects })
      setReferenceStatus('ready')
    } catch (reason) {
      if (requestVersion !== referenceLoadVersion.current) return
      setReferenceStatus('error')
      throw reason
    }
  }, [api])

  const refreshRelationships = useCallback(async () => {
    const requestVersion = ++referenceLoadVersion.current
    setReferenceStatus('loading')
    try {
      const [users, groups, rights, roles] = await Promise.all([
        api.request<unknown>('/users'), api.request<unknown>('/groups'),
        api.request<unknown>('/rights'), api.request<unknown>('/roles'),
      ])
      if (requestVersion !== referenceLoadVersion.current) return
      setReferences(current => ({ ...current, users: asEntityList(users), groups: asEntityList(groups), rights: asEntityList(rights), roles: asEntityList(roles) }))
      setReferenceStatus('ready')
    } catch (reason) {
      if (requestVersion !== referenceLoadVersion.current) return
      setReferenceStatus('error')
      throw reason
    }
  }, [api])

  const refresh = useCallback(async () => {
    if (!login || passwordRequired) return
    setError('')
    try {
      if (section === 'masterdata') {
        await Promise.all([loadRecords(recordKind), loadRecordCounts(recordKind)])
      }
      else if (isAssignmentSection(section)) await refreshRelationships()
      else if (['permissions', 'queries', 'objects'].includes(section)) await loadReferences()
    } catch (reason) {
      if (isAssignmentSection(section)) setRelationshipMutationError(friendlyError(reason))
      else setError(friendlyError(reason))
    }
  }, [login, passwordRequired, section, recordKind, loadRecords, loadRecordCounts, loadReferences, refreshRelationships])

  const refreshMasterdata = useCallback(() => {
    if (!login || passwordRequired) return
    setError('')
    void Promise.all([loadRecords(recordKind), loadRecordCounts(recordKind, true)])
      .catch(reason => setError(friendlyError(reason)))
  }, [login, passwordRequired, recordKind, loadRecords, loadRecordCounts])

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
    if (!login || !pendingLoginFocus.current) return
    if (passwordRequired) {
      passwordHeadingRef.current?.focus()
      pendingLoginFocus.current = null
      return
    }
    mainHeadingRef.current?.focus()
    pendingLoginFocus.current = null
  }, [login, passwordRequired])

  useEffect(() => {
    if (!login || !pendingLoginFocus.current) return
    if (passwordRequired) {
      passwordHeadingRef.current?.focus()
      pendingLoginFocus.current = null
      return
    }
    mainHeadingRef.current?.focus()
    pendingLoginFocus.current = null
  }, [login, passwordRequired])

  useEffect(() => {
    if (!resetOpen && !deleteTarget && focusReturn) {
      focusReturn.focus()
      setFocusReturn(null)
    }
  }, [resetOpen, deleteTarget, focusReturn])

  useEffect(() => {
    function markFormChanged(event: Event) {
      const field = event.target
      if (section !== 'masterdata' || !(field instanceof HTMLInputElement) || !field.closest('#task')) return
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

  useEffect(() => {
    function restoreLocationFromAddress() {
      const emptyAddress = window.location.hash === '' || window.location.hash === '#'
      const requestedLocation = emptyAddress ? defaultLocation : locationFromHash(window.location.hash, recordKind)
      if (!requestedLocation) return
      if (!changeLocation(requestedLocation)) window.history.forward()
    }
    window.addEventListener('popstate', restoreLocationFromAddress)
    return () => window.removeEventListener('popstate', restoreLocationFromAddress)
  }, [section, recordFormDirty, recordKind])

  useEffect(() => {
    function markEditFormChanged(event: Event) {
      const field = event.target
      if (!(field instanceof HTMLInputElement) || field.name !== 'name' && field.name !== 'password' || !field.closest('.edit-record')) return
      setRecordFormDirty(true)
    }
    document.addEventListener('input', markEditFormChanged, true)
    document.addEventListener('change', markEditFormChanged, true)
    return () => {
      document.removeEventListener('input', markEditFormChanged, true)
      document.removeEventListener('change', markEditFormChanged, true)
    }
  }, [])

  async function submitLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const loggedIn = await run(async () => {
      const result = await api.login(String(data.get('username')), String(data.get('password')))
      let requiresPasswordChange = false
      try { await api.request(`/users/${result.userId}`) }
      catch (reason) { if (isPasswordChangeRequired(reason)) requiresPasswordChange = true; else throw reason }
      pendingLoginFocus.current = requiresPasswordChange ? 'password' : 'main'
      setPasswordRequired(requiresPasswordChange)
      setLogin(result)
    })
    if (!loggedIn) {
      pendingLoginFocus.current = null
      setLogin(null)
    }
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
      recordKinds.forEach(item => updateRecordCount(item.id, undefined))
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
          recordKinds.forEach(item => updateRecordCount(item.id, undefined))
          throw new Error('Der Neustart wurde abgebrochen. Der bisherige Zustand bleibt erhalten; das Initialpasswort konnte nicht ausgegeben werden.')
        }
      }
      if (status !== 'COMPLETED') throw new Error('Der Neustart konnte nicht abgeschlossen werden.')
      api.csrf = ''
      setLogin(null)
      setRecords([])
      recordKinds.forEach(item => updateRecordCount(item.id, undefined))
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

  function changeLocation(target: AppLocation): boolean {
    const sectionChanged = target.section !== section
    const kindChanged = target.section === 'masterdata' && target.recordKind !== recordKind
    if (!sectionChanged && !kindChanged) return true
    const warning = sectionChanged
      ? `Nicht gespeicherte Eingaben im Formular für ${singularRecordName(recordKind)} gehen verloren, wenn Sie zu „${navigation.find(item => item.id === target.section)!.title}“ wechseln. Möchten Sie fortfahren?`
      : `Nicht gespeicherte Eingaben im Formular für ${singularRecordName(recordKind)} gehen verloren, wenn Sie zu ${recordKinds.find(item => item.id === target.recordKind)!.title} wechseln. Möchten Sie fortfahren?`
    if (recordFormDirty && !window.confirm(warning)) return false
    setRecordFormDirty(false)
    recordLoadVersion.current++
    recordContext.current = { section: target.section, recordKind: target.recordKind }
    if (kindChanged) {
      setRecordKind(target.recordKind)
      setRecords([])
      setRecordStatus('idle')
      recordCountLoadVersion.current++
    }
    if (sectionChanged) setSection(target.section)
    setError('')
    setMessage('')
    return true
  }

  function navigateTo(target: AppLocation) {
    const unchanged = target.section === section && (target.section !== 'masterdata' || target.recordKind === recordKind)
    if (unchanged) return
    if (changeLocation(target)) window.history.pushState(null, '', `#${addressFor(target)}`)
  }

  function navigateToSection(nextSection: Section) { navigateTo({ section: nextSection, recordKind }) }

  function navigateToRecordKind(nextKind: RecordKind): boolean {
    navigateTo({ section: 'masterdata', recordKind: nextKind })
    return recordContext.current.recordKind === nextKind
  }

  if (!login) return <main className="login-shell"><div className="brand-mark">S</div><p className="eyebrow">LOKALE REFERENZANWENDUNG</p><h1>Security Web Admin</h1><p className="muted">Melden Sie sich mit dem beim Serverstart im Terminal ausgegebenen Seed-Zugang an.</p>
      <Notice />{error && <Feedback kind="error">{error}</Feedback>}{message && <Feedback kind="success">{message}</Feedback>}
    <form className="panel form-grid login-form" onSubmit={submitLogin}><label>Benutzername<input autoComplete="username" name="username" required defaultValue="security_admin" /></label><label>Passwort<input autoComplete="current-password" name="password" type="password" required /></label><button disabled={busy}>{busy ? 'Anmeldung läuft …' : 'Anmelden'}</button></form></main>

  const activeSection = navigation.find(item => item.id === section)!
  const interfaceBusy = busy || resetBusy
  return <div className="app-shell"><aside className="sidebar"><a className="brand" href="#start" onClick={event => event.preventDefault()}><div className="brand-mark">S</div><div><strong>Security</strong><small>WEB ADMIN</small></div></a><p className="nav-label">AUFGABEN</p><nav aria-label="Verwaltungsaufgaben">{navigation.filter(item => item.id !== 'administration' && item.id !== 'history').map(item => <button key={item.id} className={section === item.id ? 'nav-item active' : 'nav-item'} aria-current={section === item.id ? 'page' : undefined} onClick={() => navigateToSection(item.id)}>{item.title}</button>)}</nav><p className="nav-label admin-nav-label">SYSTEM</p><nav aria-label="Administration"><button className={section === 'administration' ? 'nav-item active' : 'nav-item'} aria-current={section === 'administration' ? 'page' : undefined} onClick={() => navigateToSection('administration')}>Administration</button></nav><nav aria-label="System"><button className={section === 'history' ? 'nav-item active' : 'nav-item'} aria-current={section === 'history' ? 'page' : undefined} onClick={() => navigateToSection('history')}>Änderungshistorie</button></nav><div className="sidebar-bottom"><span className="online-dot" /> Nur lokal · Änderungen gelten bis zum Beenden; dann gehen alle Änderungen verloren.</div></aside>
    <main className="main"><a className="skip-link" href="#task">Zum Inhalt springen</a><header className="topbar"><div><p className="eyebrow">LOKALE SICHERHEITSDEMO</p><h1 ref={mainHeadingRef} tabIndex={-1}>{activeSection.title}</h1>{activeSection.description && <p className="muted">{activeSection.description}</p>}</div><div className="profile"><span className="avatar" aria-hidden="true">{login.username.slice(0, 1).toUpperCase()}</span><span>{login.username}</span><button className="button-quiet" onClick={() => void logout()} disabled={busy}>Abmelden</button></div></header>
      <Notice />
      {passwordRequired ? <section className="panel password-panel"><div className="section-heading"><div><p className="eyebrow">ERSTANMELDUNG</p><h2 ref={passwordHeadingRef} tabIndex={-1}>Passwortwechsel erforderlich</h2></div></div><p>Vor der Verwaltung muss ein eigenes Passwort festgelegt werden.</p>{error && <Feedback kind="error">{error}</Feedback>}<form className="form-grid" onSubmit={submitPassword}><label>Aktuelles Passwort<input name="oldPassword" type="password" autoComplete="current-password" required /></label><label>Neues Passwort (mindestens 8 Zeichen)<input name="newPassword" type="password" autoComplete="new-password" minLength={8} required /></label><button disabled={busy}>{busy ? 'Wird gespeichert …' : 'Passwort ändern'}</button><button type="button" className="button-quiet" onClick={() => void logout()} disabled={busy}>Abmelden</button></form></section> : <>
        <div className="global-feedback" aria-live="polite">{error && <Feedback kind="error">{error}</Feedback>}{message && <Feedback kind="success">{message}</Feedback>}</div>
        {resetBusy && <Feedback kind="success">Neustart läuft. Sitzungen und Demo-Zustand werden erneuert …</Feedback>}
        <div id="task" tabIndex={-1}>
          {section === 'masterdata' && <RecordTask kind={recordKind} counts={recordCounts} dirty={recordFormDirty} onKindChange={navigateToRecordKind} onDirtyChange={setRecordFormDirty} records={records} status={recordStatus} busy={interfaceBusy} onCreate={submitCreate} onUpdate={update} onDelete={item => { const trigger = document.activeElement as HTMLElement; setFocusReturn(trigger); setDeleteTarget({ item, label: entityLabel(recordKind, item), kind: recordKind }) }} onRefresh={refreshMasterdata} />}
          {isAssignmentSection(section) && <RelationshipTask key={section} kind={section === 'group-members' ? 'groups' : 'roles'} api={api} references={references} status={referenceStatus} busy={interfaceBusy} mutationError={relationshipMutationError} setMutationError={setRelationshipMutationError} clearMutationError={() => setRelationshipMutationError('')} run={run} onRefresh={() => { void refreshRelationships().catch(reason => setRelationshipMutationError(friendlyError(reason))) }} />}
          {section === 'permissions' && <PermissionTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
          {section === 'queries' && <QueryTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
          {section === 'objects' && <ObjectTask api={api} references={references} status={referenceStatus} busy={interfaceBusy} run={run} onRefresh={() => void refresh()} />}
          {section === 'administration' && <section className="panel administration-panel"><div className="section-heading"><div><p className="eyebrow">SELTENE SYSTEMAKTION</p><h2>Demo-Zustand zurücksetzen</h2></div></div><p>Beim Zurücksetzen werden alle Demo-Daten und Sitzungen verworfen. Ein neuer leerer Zustand wird gestartet; das zufällige Initialpasswort wird ausschließlich im Serverterminal ausgegeben.</p><button className="button-danger" onClick={event => openResetDialog(event.currentTarget)} disabled={busy || resetBusy}>{resetBusy ? 'Neustart läuft …' : 'Zustand zurücksetzen'}</button></section>}
          {section === 'history' && <AuditHistoryTask api={api} />}
        </div>
      </>}
    </main>
    {resetOpen && <ConfirmDialog title="Demo-Zustand zurücksetzen?" description={resetBusy ? 'Der neue Zustand wird gestartet. Alle Sitzungen werden beendet. Das Initialpasswort erscheint ausschließlich im Serverterminal.' : 'Alle Demo-Daten und Sitzungen werden verworfen. Ein neues zufälliges Initialpasswort erscheint ausschließlich im Serverterminal.'} confirmLabel={resetBusy ? 'Neustart läuft …' : 'Bestätigen und zurücksetzen'} busy={resetBusy} onCancel={() => setResetOpen(false)} onConfirm={() => void reset()} />}
    {deleteTarget && <ConfirmDialog title="Eintrag löschen?" description={`„${deleteTarget.label}“ wird dauerhaft aus dem aktuellen Demo-Zustand entfernt.`} confirmLabel="Eintrag löschen" busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => void removeRecord()} />}
  </div>
}

type RecordTaskProps = { kind: RecordKind; counts: Partial<Record<RecordKind, number>>; dirty: boolean; onKindChange: (kind: RecordKind) => boolean; onDirtyChange: (dirty: boolean) => void; records: Entity[]; status: Status; busy: boolean; onCreate: (event: FormEvent<HTMLFormElement>) => Promise<boolean>; onUpdate: (item: Entity, name: string, password: string) => Promise<boolean>; onDelete: (item: Entity) => void; onRefresh: () => void }

function RecordTask({ kind, counts, onKindChange, status, onRefresh, ...panelProps }: RecordTaskProps) {
  function handleTabKey(event: ReactKeyboardEvent<HTMLDivElement>) {
    const current = recordKinds.findIndex(item => item.id === kind)
    const last = recordKinds.length - 1
    const nextIndex = event.key === 'ArrowRight' ? Math.min(current + 1, last) : event.key === 'ArrowLeft' ? Math.max(current - 1, 0) : event.key === 'Home' ? 0 : event.key === 'End' ? last : -1
    if (nextIndex < 0) return
    event.preventDefault()
    const nextKind = recordKinds[nextIndex].id
    if (nextKind !== kind && onKindChange(nextKind)) document.getElementById(`masterdata-tab-${nextKind}`)?.focus()
  }
  return <section className="panel task-panel masterdata-task">
    <div className="view-tabs" role="tablist" aria-label="Objekttyp" onKeyDown={handleTabKey}>
      {recordKinds.map(item => <button key={item.id} id={`masterdata-tab-${item.id}`} type="button" role="tab" aria-selected={kind === item.id} aria-controls="masterdata-panel" tabIndex={kind === item.id ? 0 : -1} className={kind === item.id ? 'button-secondary selected' : 'button-secondary'} onClick={() => onKindChange(item.id)}><span className="tab-title">{item.title}</span>{counts[item.id] !== undefined && <span className="tab-count"> ({counts[item.id]})</span>}</button>)}
    </div>
    <div id="masterdata-panel" role="tabpanel" aria-labelledby={`masterdata-tab-${kind}`}>
      <RecordPanel key={kind} kind={kind} status={status} onRefresh={onRefresh} {...panelProps} />
    </div>
  </section>
}

function RecordPanel({ kind, dirty, onDirtyChange, records, status, busy, onCreate, onUpdate, onDelete, onRefresh }: Omit<RecordTaskProps, 'onKindChange' | 'counts'>) {
  const [mode, setMode] = useState<'list' | 'create'>('list')
  const [editing, setEditing] = useState<number | null>(null)
  function setDirty(dirty: boolean) { onDirtyChange(dirty) }
  function confirmTransition(destination: string) {
    return !dirty || window.confirm(`Nicht gespeicherte Eingaben im Formular für ${singularRecordName(kind)} gehen verloren, wenn Sie ${destination} wechseln. Möchten Sie fortfahren?`)
  }
  return <>
    <div className="task-toolbar masterdata-toolbar"><div className="action-row"><button type="button" className={mode === 'create' ? 'button-secondary selected' : 'button-primary'} onClick={() => { if (!confirmTransition('zu einem neuen Formular')) return; setDirty(false); setMode('create'); setEditing(null) }}>Neu anlegen</button><button type="button" className="button-quiet" onClick={onRefresh} disabled={status === 'loading'}>Aktualisieren</button></div></div>
    {mode === 'create' ? <section className="masterdata-content"><div className="section-heading"><h2>{singularRecordName(kind)} anlegen</h2></div><CreateRecordForm kind={kind} busy={busy} onSubmit={onCreate} onCancel={() => setMode('list')} /></section> : <section className="masterdata-content data-panel"><ListState status={status} count={records.length} kind={kind} onRetry={onRefresh} />{status === 'ready' && records.length > 0 && <ul className="record-list">{records.map((item, index) => <li className="record-card" key={`${kind}-${readNumber(item.id) ?? index}`}>{editing === index ? <form className="edit-record form-grid" onSubmit={event => { event.preventDefault(); const data = new FormData(event.currentTarget); void onUpdate(item, String(data.get('name')), String(data.get('password') ?? '')).then(saved => { if (saved) setEditing(null) }) }}><label>{kind === 'users' ? 'Benutzername' : 'Name'}<input name="name" defaultValue={entityName(kind, item)} required maxLength={kind === 'users' ? 30 : 100} aria-describedby={`record-name-help-${index}`} /></label>{kind === 'users' && <label>Neues Passwort (optional)<input name="password" type="password" minLength={8} autoComplete="new-password" /></label>}<p id={`record-name-help-${index}`} className="field-help">Änderungen werden erst beim Speichern übernommen.</p><div className="action-row"><button className="button-primary" disabled={busy}>{busy ? 'Wird gespeichert …' : 'Speichern'}</button><button type="button" className="button-secondary" onClick={() => setEditing(null)} disabled={busy}>Abbrechen</button></div></form> : <><div><strong>{entityName(kind, item)}</strong><RecordDescription kind={kind} item={item} /></div><div className="action-row"><button className="button-secondary" onClick={() => setEditing(index)} disabled={busy}>Bearbeiten</button><button className="text-danger" onClick={() => onDelete(item)} disabled={busy}>Löschen</button></div></>}</li>)}</ul>}</section>}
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

function RelationshipTask({ kind, api, references, status, busy, mutationError, setMutationError, clearMutationError, run, onRefresh }: TaskProps & { kind: 'groups' | 'roles'; mutationError: string; setMutationError: (description: string) => void; clearMutationError: () => void }) {
  const [selection, setSelection] = useState<number | null>(null)
  const [masterQuery, setMasterQuery] = useState('')
  const [detailQuery, setDetailQuery] = useState('')
  const [selectedCandidate, setSelectedCandidate] = useState('')
  const [activeCandidateIndex, setActiveCandidateIndex] = useState(0)
  const [undo, setUndo] = useState<{ type: string; id: number; label: string; collectionId: number; collectionName: string; kind: 'groups' | 'roles' } | null>(null)
  const [prioritizedRelation, setPrioritizedRelation] = useState<{ type: string; id: number; collectionId: number } | null>(null)
  const [highlightedRelation, setHighlightedRelation] = useState<{ type: string; id: number; collectionId: number } | null>(null)
  const [announcement, setAnnouncement] = useState('')
  const [drillDownParents, setDrillDownParents] = useState<number[]>([])
  const pendingRelationshipFocus = useRef<'undo' | 'row' | 'heading' | null>(null)
  const detailHeadingRef = useRef<HTMLHeadingElement>(null)
  const list = kind === 'groups' ? references.groups : references.roles
  const selected = list.find(item => readNumber(item.id) === selection)
  const collectionId = selected ? readNumber(selected.id) : undefined
  const collectionName = selected ? entityName(kind, selected) : ''
  const systemRole = kind === 'roles' && Boolean(selected && isKnownSystemRole(entityName('roles', selected)))
  const relations = selected && Array.isArray(kind === 'groups' ? selected.members : selected.containedRights)
    ? (kind === 'groups' ? selected.members : selected.containedRights) as unknown[] : []
  const filteredList = list.map(item => ({ item, name: entityName(kind, item) }))
    .filter(entry => entry.name.toLocaleLowerCase().includes(masterQuery.trim().toLocaleLowerCase()))
    .sort((left, right) => left.name.localeCompare(right.name, 'de'))
  const graphIncomplete = kind === 'groups' ? references.groups.some(group => !Array.isArray(group.members))
    : references.roles.some(role => !Array.isArray(role.containedRights))
  const candidateItems = kind === 'groups'
    ? [...references.users.map(item => ({ item, type: 'USER', source: 'users' as RecordKind })), ...references.groups.map(item => ({ item, type: 'GROUP', source: 'groups' as RecordKind }))]
    : [...references.rights.map(item => ({ item, type: 'RIGHT', source: 'rights' as RecordKind })), ...references.roles.map(item => ({ item, type: 'ROLE', source: 'roles' as RecordKind }))]
  const candidates = candidateItems.flatMap(({ item, type, source }) => {
    const id = readNumber(item.id)
    if (id === undefined) return []
    const duplicate = relations.some(value => isRecord(value) && value.type === type && readNumber(value.value) === id)
    const self = kind === 'groups' ? type === 'GROUP' && id === collectionId : false
    const cycle = kind === 'groups' ? type === 'GROUP' && collectionId !== undefined && reachesGroup(references.groups, id, collectionId)
      : type === 'ROLE' && collectionId !== undefined && reachesRole(references.roles, id, collectionId)
    return duplicate || self || cycle ? [] : [{ id, type, label: `${entityName(source, item)} (${relationTypeLabel(type)})` }]
  }).filter(item => item.label.toLocaleLowerCase().includes(detailQuery.trim().toLocaleLowerCase()))
  const protectedNote = 'Diese Systemrolle ist geschützt. Ihr Inhalt kann hier nicht geändert werden.'

  useEffect(() => {
    if (status !== 'ready' || !pendingRelationshipFocus.current) return
    const pendingFocus = pendingRelationshipFocus.current
    pendingRelationshipFocus.current = null
    if (pendingFocus === 'heading') detailHeadingRef.current?.focus()
    if (pendingFocus === 'undo') document.querySelector<HTMLButtonElement>('.relationship-undo-row button.button-secondary')?.focus()
    if (pendingFocus === 'row') {
      const restoredName = announcement.replace(/^Zuordnung zu | wurde wiederhergestellt\.$/g, '')
      Array.from(document.querySelectorAll<HTMLButtonElement>('.relationship-detail .record-card button[aria-label]'))
        .find(button => button.getAttribute('aria-label')?.includes(restoredName))?.focus()
    }
  }, [status, announcement, selection])

  useEffect(() => {
    if (!highlightedRelation) return
    const timer = window.setTimeout(() => setHighlightedRelation(null), 5000)
    return () => window.clearTimeout(timer)
  }, [highlightedRelation])

  function clearCandidate() { setDetailQuery(''); setSelectedCandidate(''); setActiveCandidateIndex(0) }
  function handleCandidateKey(event: ReactKeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown' && candidates.length > 0) {
      event.preventDefault()
      setActiveCandidateIndex(index => (index + 1) % candidates.length)
    }
    if (event.key === 'ArrowUp' && candidates.length > 0) {
      event.preventDefault()
      setActiveCandidateIndex(index => (index + candidates.length - 1) % candidates.length)
    }
    if (event.key === 'Enter' && candidates[activeCandidateIndex]) {
      event.preventDefault()
      const candidate = candidates[activeCandidateIndex]
      const candidateValue = `${candidate.type}|${candidate.id}`
      if (candidateValue === selectedCandidate) event.currentTarget.form?.requestSubmit()
      else setSelectedCandidate(candidateValue)
    }
    if (event.key === 'Escape') {
      setSelectedCandidate('')
      setDetailQuery('')
    }
  }
  function chooseCollection(item: Entity) {
    clearMutationError()
    pendingRelationshipFocus.current = 'heading'
    setSelection(readNumber(item.id) ?? null)
    clearCandidate()
    setUndo(null)
    setAnnouncement('')
    setDrillDownParents([])
  }
  async function addRelation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selected || collectionId === undefined || !selectedCandidate || systemRole) return
    clearMutationError()
    const [type, rawId] = selectedCandidate.split('|')
    const id = Number(rawId)
    if (!Number.isFinite(id)) return
    setUndo(null)
    const suffix = kind === 'groups' ? `members/${type}` : `authorities/${type}`
    const saved = await run(async () => { await api.request(`/${kind}/${collectionId}/${suffix}/${id}`, 'PUT') }, undefined, setMutationError)
    if (saved) {
      const addedRelation = { type, id, collectionId }
      setPrioritizedRelation(addedRelation)
      setHighlightedRelation(addedRelation)
      setAnnouncement('Zuordnung wurde hinzugefügt.')
      pendingRelationshipFocus.current = 'heading'
      clearCandidate()
      onRefresh()
    }
  }
  async function removeRelation(type: string, id: number, label: string) {
    if (!selected || collectionId === undefined || systemRole) return
    clearMutationError()
    setUndo(null)
    setPrioritizedRelation(null)
    setHighlightedRelation(null)
    const suffix = kind === 'groups' ? `members/${type}` : `authorities/${type}`
    const removed = await run(async () => { await api.request(`/${kind}/${collectionId}/${suffix}/${id}`, 'DELETE') }, undefined, setMutationError)
    if (!removed) return
    setPrioritizedRelation(null)
    setHighlightedRelation(null)
    setUndo({ type, id, label, collectionId, collectionName, kind })
    setAnnouncement(`Zuordnung zu ${label} wurde entfernt. Rückgängig ist möglich.`)
    pendingRelationshipFocus.current = 'undo'
    onRefresh()
  }
  async function restoreRelation() {
    if (!undo) return
    clearMutationError()
    const pendingUndo = undo
    setUndo(null)
    const suffix = pendingUndo.kind === 'groups' ? `members/${pendingUndo.type}` : `authorities/${pendingUndo.type}`
    const restored = await run(async () => { await api.request(`/${pendingUndo.kind}/${pendingUndo.collectionId}/${suffix}/${pendingUndo.id}`, 'PUT') }, undefined, setMutationError)
    if (restored) {
      setPrioritizedRelation(null)
      setHighlightedRelation(null)
      setAnnouncement(`Zuordnung zu ${pendingUndo.label} wurde wiederhergestellt.`)
      pendingRelationshipFocus.current = 'row'
      onRefresh()
    } else {
      setAnnouncement(`Die Zuordnung zu ${pendingUndo.label} konnte nicht wiederhergestellt werden. Die aktuellen Daten werden neu geladen.`)
      onRefresh()
    }
  }
  function drillIntoRole(item: Entity) {
    setUndo(null)
    if (collectionId !== undefined) setDrillDownParents(parents => [...parents, collectionId])
    pendingRelationshipFocus.current = 'heading'
    setSelection(readNumber(item.id) ?? null)
    clearCandidate()
    setUndo(null)
  }
  function returnToParentRole() {
    const parentRole = drillDownParents.at(-1)
    if (parentRole === undefined) return
    pendingRelationshipFocus.current = 'heading'
    setSelection(parentRole)
    setDrillDownParents(parents => parents.slice(0, -1))
    clearCandidate()
  }
  return <section className="panel task-panel relationships-task">
    <TaskHeading eyebrow={kind === 'groups' ? 'MITGLIEDSCHAFTEN' : 'ROLLENINHALT'} title={kind === 'groups' ? 'Gruppenmitglieder verwalten' : 'Rolleninhalte verwalten'} onRefresh={() => { setUndo(null); setHighlightedRelation(null); clearMutationError(); onRefresh() }} loading={status === 'loading'} />
    <div className="relationship-body">
    {mutationError && <p className="alert error" role="alert">{mutationError}</p>}
    {status === 'error' ? <div className="load-error"><p role="alert">{kind === 'groups' ? 'Gruppen, Mitglieder und Referenzen' : 'Rollen und ihre direkten Inhalte'} konnten nicht geladen werden.</p><button className="button-secondary" onClick={onRefresh}>Erneut versuchen</button></div> : status === 'loading' || status === 'idle' ? <Loading label={`${kind === 'groups' ? 'Gruppen' : 'Rollen'} werden geladen …`} /> : list.length === 0 ? <p className="inline-empty">Noch keine {kind === 'groups' ? 'Gruppen' : 'Rollen'} vorhanden. Legen Sie zuerst einen Eintrag im Bereich Stammdaten an.</p> : <div className="relationship-layout">
      <aside className="relationship-master" aria-label={kind === 'groups' ? 'Gruppen auswählen' : 'Rollen auswählen'}>
        <label>{kind === 'groups' ? 'Gruppen durchsuchen' : 'Rollen durchsuchen'}<input type="search" value={masterQuery} onChange={event => { setMasterQuery(event.target.value); setUndo(null) }} placeholder="Name eingeben" /></label>
        {filteredList.length ? <ul className="relationship-master-list">{filteredList.map(({ item, name }) => <li key={readNumber(item.id)}><button type="button" aria-label={name} className={selection === readNumber(item.id) ? 'relationship-master-item selected' : 'relationship-master-item'} aria-current={selection === readNumber(item.id) ? 'true' : undefined} onClick={() => chooseCollection(item)}><span>{name}</span><small>{kind === 'groups' ? 'Gruppe' : isKnownSystemRole(name) ? 'Geschützte Systemrolle' : 'Rolle'}</small></button></li>)}</ul> : <p className="inline-empty">Keine passenden {kind === 'groups' ? 'Gruppen' : 'Rollen'} gefunden.</p>}
      </aside>
      <div className="relationship-detail" aria-live="off">
        {!selected ? <p className="inline-empty">Wählen Sie eine {kind === 'groups' ? 'Gruppe' : 'Rolle'}, um ihre direkten Zuordnungen anzusehen.</p> : <>
          <div className="relationship-detail-heading"><div>{drillDownParents.length > 0 && <button className="button-quiet relationship-back" onClick={returnToParentRole}>Zurück zur vorherigen Rolle</button>}<h3 tabIndex={-1} ref={detailHeadingRef}>{collectionName}</h3><p className="muted">{kind === 'groups' ? 'Gruppe' : 'Rolle'} · {relations.length} {kind === 'groups' ? 'Mitglieder' : 'direkte Zuordnungen'}</p></div></div>
          {systemRole && <div className="protected-role"><strong>Geschützte Systemrolle</strong><p>{protectedNote}</p><small>Geschützt sind hier nur die bekannten Systemrollen; weitere Schutzmerkmale sind nicht verfügbar.</small></div>}
          {graphIncomplete && !systemRole && <p className="field-help relationship-limitation">Zyklusprüfungen berücksichtigen nur die geladenen direkten Zuordnungen.</p>}
          {!systemRole && <form className="relationship-add" onSubmit={event => void addRelation(event)}>
            <h4>{kind === 'groups' ? 'Mitglied hinzufügen' : 'Recht oder Rolle hinzufügen'}</h4>
            {kind === 'roles' && <p className="field-help">Direkte Rechte und enthaltene Rollen werden getrennt angezeigt. Effektive Rechte werden hier nicht berechnet.</p>}
            <div className="relationship-entry-row"><div className="relationship-search"><label>{kind === 'groups' ? 'Mitglied hinzufügen' : 'Recht oder Rolle hinzufügen'}<input type="search" role="combobox" aria-expanded={Boolean(detailQuery)} aria-controls="relationship-candidates" aria-autocomplete="list" aria-activedescendant={detailQuery && candidates[activeCandidateIndex] ? `relationship-candidate-${candidates[activeCandidateIndex].type}-${candidates[activeCandidateIndex].id}` : undefined} autoComplete="off" value={detailQuery} onKeyDown={handleCandidateKey} onChange={event => { setDetailQuery(event.target.value); setSelectedCandidate(''); setActiveCandidateIndex(0); setUndo(null) }} placeholder={kind === 'groups' ? 'Person oder Gruppe suchen' : 'Recht oder Rolle suchen'} /></label>
              {detailQuery && <ul id="relationship-candidates" className="relationship-candidates" role="listbox" aria-label="Passende Einträge">{candidates.map((candidate, index) => <li id={`relationship-candidate-${candidate.type}-${candidate.id}`} key={`${candidate.type}-${candidate.id}`} role="option" aria-selected={selectedCandidate === `${candidate.type}|${candidate.id}`} className={index === activeCandidateIndex ? 'active' : ''} onMouseMove={() => setActiveCandidateIndex(index)} onClick={() => setSelectedCandidate(`${candidate.type}|${candidate.id}`)}>{candidate.label}</li>)}{candidates.length === 0 && <li className="field-help">Keine passenden Einträge gefunden. Bereits zugeordnete oder ungültige Einträge werden nicht angeboten.</li>}</ul>}
            </div><button className="button-primary" disabled={busy || !selectedCandidate}>{busy ? 'Wird gespeichert …' : 'Hinzufügen'}</button></div>
          </form>}
          {kind === 'groups' ? <section className="relationship-content"><h4>Mitglieder</h4>{relations.length === 0 && !(undo?.kind === 'groups' && undo.collectionId === collectionId) ? <p className="inline-empty">Für diese Gruppe sind noch keine Mitglieder zugeordnet.</p> : <ul className="record-list">{undo?.kind === 'groups' && undo.collectionId === collectionId && <UndoRelationshipRow undo={undo} busy={busy} onRestore={() => void restoreRelation()} onClose={() => setUndo(null)} />}{orderRelations(relations, prioritizedRelation, collectionId).map((value, index) => <RelationshipRow key={`${relationKey(value)}-${index}`} reference={value} references={references} collectionName={collectionName} collectionKind="groups" busy={busy} onRemove={removeRelation} highlighted={isLatestRelation(value, highlightedRelation, collectionId)} />)}</ul>}</section> : <>
            <section className="relationship-content"><h4>Direkte Rechte</h4>{relationRows(relations, 'RIGHT').length === 0 && !(undo?.kind === 'roles' && undo.type === 'RIGHT' && undo.collectionId === collectionId) ? <p className="inline-empty">Für diese Rolle sind noch keine direkten Rechte zugeordnet.</p> : <ul className="record-list">{undo?.kind === 'roles' && undo.type === 'RIGHT' && undo.collectionId === collectionId && <UndoRelationshipRow undo={undo} busy={busy} onRestore={() => void restoreRelation()} onClose={() => setUndo(null)} />}{orderRelations(relationRows(relations, 'RIGHT'), prioritizedRelation, collectionId).map((value, index) => <RelationshipRow key={`${relationKey(value)}-${index}`} reference={value} references={references} collectionName={collectionName} collectionKind="roles" busy={busy} onRemove={removeRelation} protectedRole={systemRole} highlighted={isLatestRelation(value, highlightedRelation, collectionId)} />)}</ul>}</section>
            <section className="relationship-content"><h4>Enthaltene Rollen</h4>{relationRows(relations, 'ROLE').length === 0 && !(undo?.kind === 'roles' && undo.type === 'ROLE' && undo.collectionId === collectionId) ? <p className="inline-empty">Diese Rolle enthält noch keine weiteren Rollen.</p> : <ul className="record-list">{undo?.kind === 'roles' && undo.type === 'ROLE' && undo.collectionId === collectionId && <UndoRelationshipRow undo={undo} busy={busy} onRestore={() => void restoreRelation()} onClose={() => setUndo(null)} />}{orderRelations(relationRows(relations, 'ROLE'), prioritizedRelation, collectionId).map((value, index) => <RoleRelationRow key={`${relationKey(value)}-${index}`} reference={value} references={references} collectionName={collectionName} busy={busy} onRemove={removeRelation} onDrillDown={drillIntoRole} protectedRole={systemRole} highlighted={isLatestRelation(value, highlightedRelation, collectionId)} />)}</ul>}</section>
            {relations.some(value => isRecord(value) && value.type !== 'RIGHT' && value.type !== 'ROLE') && <section className="relationship-content"><h4>Nicht zuordenbare Inhalte</h4><ul className="record-list">{relations.filter(value => isRecord(value) && value.type !== 'RIGHT' && value.type !== 'ROLE').map((value, index) => <RelationshipRow key={`${relationKey(value)}-${index}`} reference={value} references={references} collectionName={collectionName} collectionKind="roles" busy={busy} protectedRole onRemove={removeRelation} />)}</ul></section>}
          </>}
        </>}
      </div>
    </div>}
    </div>
    <p className="relationship-announcement" role="status" aria-live="polite">{announcement}</p>
  </section>
}

function RelationshipRow({ reference, references, collectionName, collectionKind, busy, onRemove, protectedRole = false, highlighted = false }: { reference: unknown; references: ReferenceData; collectionName: string; collectionKind: 'groups' | 'roles'; busy: boolean; onRemove: (type: string, id: number, label: string) => void; protectedRole?: boolean; highlighted?: boolean }) {
  const relation = isRecord(reference) ? reference : {}
  const type = String(relation.type ?? '')
  const id = readNumber(relation.value)
  const rawLabel = lookupReference(references, type, id)
  const unresolved = rawLabel === 'Nicht auflösbare Referenz'
  const label = unresolved ? 'Zuordnung kann nicht zugeordnet werden' : `${rawLabel} (${relationTypeLabel(type)})`
  const descriptionId = `relationship-unresolved-${type}-${id ?? 'unknown'}`
  return <li className={`record-card${highlighted ? ' relationship-added' : ''}`}><div><strong>{label}</strong>{highlighted && <span className="relationship-added-marker">Neu hinzugefügt</span>}{unresolved && <p id={descriptionId} className="record-description">Die zugehörigen Daten fehlen. Laden Sie die Referenzen neu; bis dahin ist das Entfernen gesperrt.</p>}</div>{!protectedRole && <button className="text-danger" aria-label={`Zuordnung zu „${rawLabel}“ aus ${collectionKind === 'groups' ? 'Gruppe' : 'Rolle'} „${collectionName}“ entfernen`} disabled={busy || unresolved || id === undefined} aria-describedby={unresolved ? descriptionId : undefined} onClick={() => id !== undefined && !unresolved && onRemove(type, id, rawLabel)}>Zuordnung entfernen</button>}</li>
}

function RoleRelationRow({ reference, references, collectionName, busy, onRemove, onDrillDown, protectedRole = false, highlighted = false }: { reference: unknown; references: ReferenceData; collectionName: string; busy: boolean; onRemove: (type: string, id: number, label: string) => void; onDrillDown: (item: Entity) => void; protectedRole?: boolean; highlighted?: boolean }) {
  const relation = isRecord(reference) ? reference : {}
  const id = readNumber(relation.value)
  const role = references.roles.find(item => readNumber(item.id) === id)
  const unresolved = !role || id === undefined
  const name = unresolved ? 'Zuordnung kann nicht zugeordnet werden' : `${entityName('roles', role!)} (Rolle)`
  const descriptionId = `relationship-role-unresolved-${id ?? 'unknown'}`
  return <li className={`record-card${highlighted ? ' relationship-added' : ''}`}><div><strong>{name}</strong>{highlighted && <span className="relationship-added-marker">Neu hinzugefügt</span>}{unresolved && <p id={descriptionId} className="record-description">Die zugehörigen Daten fehlen. Laden Sie die Referenzen neu; bis dahin ist das Entfernen gesperrt.</p>}</div><div className="action-row">{role && <button className="button-secondary" aria-label={`Rolle „${entityName('roles', role)}“ öffnen`} onClick={() => onDrillDown(role)}>Rolle öffnen</button>}{!protectedRole && <button className="text-danger" aria-label={`Zuordnung zu „${unresolved ? name : entityName('roles', role!)}“ aus Rolle „${collectionName}“ entfernen`} disabled={busy || unresolved} aria-describedby={unresolved ? descriptionId : undefined} onClick={() => id !== undefined && !unresolved && onRemove('ROLE', id, entityName('roles', role!))}>Zuordnung entfernen</button>}</div></li>
}

function relationRows(relations: unknown[], type: string): unknown[] { return relations.filter(value => isRecord(value) && value.type === type) }
function isLatestRelation(value: unknown, latest: { type: string; id: number; collectionId: number } | null, collectionId?: number): boolean {
  if (collectionId !== undefined && latest?.collectionId !== collectionId) return false
  return Boolean(latest && isRecord(value) && value.type === latest.type && readNumber(value.value) === latest.id)
}
function orderRelations(relations: unknown[], latest: { type: string; id: number; collectionId: number } | null, collectionId?: number): unknown[] {
  if (!latest) return relations
  const latestIndex = relations.findIndex(value => isLatestRelation(value, latest, collectionId))
  return latestIndex <= 0 ? relations : [relations[latestIndex], ...relations.slice(0, latestIndex), ...relations.slice(latestIndex + 1)]
}
function UndoRelationshipRow({ undo, busy, onRestore, onClose }: { undo: { label: string; collectionName: string }; busy: boolean; onRestore: () => void; onClose: () => void }) {
  return <li className="relationship-undo-row"><span>{undo.label} wurde aus „{undo.collectionName}“ entfernt.</span><div><button className="button-secondary" onClick={onRestore} disabled={busy}>Rückgängig</button><button className="button-quiet" onClick={onClose}>Schließen</button></div></li>
}
function relationKey(value: unknown): string { if (!isRecord(value)) return 'unknown'; return `${String(value.type ?? 'unknown')}-${readNumber(value.value) ?? 'unknown'}` }
function relationTypeLabel(type: string): string { return type === 'USER' ? 'Benutzer' : type === 'GROUP' ? 'Gruppe' : type === 'RIGHT' ? 'Recht' : 'Rolle' }
function isKnownSystemRole(name: string): boolean { return name === 'Security Administrator' || name === 'Security GroupMaintainer' }
function reachesGroup(groups: Entity[], start: number, target: number, visited = new Set<number>()): boolean {
  if (start === target) return true
  if (visited.has(start)) return false
  visited.add(start)
  const group = groups.find(item => readNumber(item.id) === start)
  const members = group && Array.isArray(group.members) ? group.members : []
  return members.some(member => isRecord(member) && member.type === 'GROUP' && readNumber(member.value) !== undefined && reachesGroup(groups, readNumber(member.value)!, target, visited))
}
function reachesRole(roles: Entity[], start: number, target: number, visited = new Set<number>()): boolean {
  if (start === target) return true
  if (visited.has(start)) return false
  visited.add(start)
  const role = roles.find(item => readNumber(item.id) === start)
  const authorities = role && Array.isArray(role.containedRights) ? role.containedRights : []
  return authorities.some(authority => isRecord(authority) && authority.type === 'ROLE' && readNumber(authority.value) !== undefined && reachesRole(roles, readNumber(authority.value)!, target, visited))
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
  const [deleteTarget, setDeleteTarget] = useState<{ id: number; label: string } | null>(null)
  const [deleteError, setDeleteError] = useState('')
  const deleteTrigger = useRef<HTMLElement | null>(null)
  const permissionOverviewHeading = useRef<HTMLHeadingElement>(null)
  const focusOverviewAfterRemoval = useRef(false)
  const subjects = [...optionsFor('users', references.users), ...optionsFor('groups', references.groups)].map(item => ({ ...item, value: `${item.type}|${item.id}`, label: `${item.label} (${item.type === 'USER' ? 'Benutzer' : 'Gruppe'})` }))
  const authorities = [...optionsFor('rights', references.rights), ...optionsFor('roles', references.roles)].map(item => ({ ...item, value: `${item.type}|${item.id}`, label: `${item.label} (${item.type === 'RIGHT' ? 'Recht' : 'Rolle'})` }))
  const targets = references.objects.map((item, index) => ({ id: item.id, type: item.typeId, value: `${item.typeId}|${item.id}`, label: `${catalogObjectLabel(item, index)} (${item.typeId === 'demo.document' ? 'Dokument' : 'Systemobjekt'})` }))
  const ready = status === 'ready' && subjects.length > 0 && targets.length > 0
  useEffect(() => {
    if (deleteTarget) return
    if (focusOverviewAfterRemoval.current) {
      focusOverviewAfterRemoval.current = false
      permissionOverviewHeading.current?.focus()
      deleteTrigger.current = null
      return
    }
    deleteTrigger.current?.focus()
    deleteTrigger.current = null
  }, [deleteTarget])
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
  async function confirmPermissionRemoval() {
    if (!deleteTarget) return
    const target = deleteTarget
    setDeleteError('')
    const removed = await run(async () => { await api.request(`/permissions/${target.id}`, 'DELETE') }, 'Berechtigung wurde entfernt.', setDeleteError)
    if (!removed) return
    focusOverviewAfterRemoval.current = true
    setDeleteTarget(null)
    await loadPermissions(subjectSelection)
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
  </form><section className="subtask"><h3 tabIndex={-1} ref={permissionOverviewHeading}>Berechtigungen für einen Benutzer oder eine Gruppe</h3>
      {permissionState === 'idle' && <p className="muted">Wählen Sie oben eine Person oder Gruppe aus, um ihre vergebenen Berechtigungen anzusehen.</p>}
      {permissionState === 'loading' && <Loading label="Berechtigungen werden geladen …" />}
      {permissionState === 'error' && <p className="alert error" role="alert">Berechtigungen konnten nicht geladen werden. Wählen Sie die Person oder Gruppe erneut aus.</p>}
      {permissionState === 'ready' && (permissionItems.length === 0 ? <p className="inline-empty">Für diese Auswahl sind keine Berechtigungen vorhanden.</p> : <PermissionList items={permissionItems} references={references} onDelete={item => { const id = readNumber(item.id); if (id === undefined || busy) return; deleteTrigger.current = document.activeElement instanceof HTMLElement ? document.activeElement : null; setDeleteError(''); setDeleteTarget({ id, label: describePermission(item, references) }) }} busy={busy} />)}
    </section>
    {deleteTarget && <ConfirmDialog title="Berechtigung entfernen?" description={`Die Berechtigung „${deleteTarget.label}“ wird dauerhaft entfernt. Der Zugriff für diese Zuordnung entfällt.`} error={deleteError} confirmLabel="Endgültig entfernen" busy={busy} onCancel={() => setDeleteTarget(null)} onConfirm={() => void confirmPermissionRemoval()} />}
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
  const [checkLamp, setCheckLamp] = useState<{ allowed: boolean; generation: number } | null>(null)
  const [checkAnnouncement, setCheckAnnouncement] = useState('')
  const answerRequestVersion = useRef(0)
  const lampGeneration = useRef(0)
  function invalidateAnswer() {
    answerRequestVersion.current++
    setHasAnswer(false)
    setCheckLamp(null)
    setCheckAnnouncement('')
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
  const complete = (!definition.needs.includes('subject') || Boolean(subjectSelection))
    && (!definition.needs.includes('authority') || Boolean(authoritySelection))
    && (!needsTarget || Boolean(targetId))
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
    if (operation === 'check') {
      setCheckLamp(null)
      setCheckAnnouncement('')
    }
    const succeeded = await run(async () => {
      const result = await api.request<unknown>(route)
      if (requestVersion === answerRequestVersion.current) {
        setAnswer(result)
        setHasAnswer(true)
        if (operation === 'check') {
          const allowed = Boolean((result as { allowed?: boolean } | null)?.allowed)
          setCheckLamp({ allowed, generation: ++lampGeneration.current })
          setCheckAnnouncement(allowed ? 'Zugriff erlaubt' : 'Zugriff nicht erlaubt')
        }
      }
    })
    if (!succeeded && requestVersion === answerRequestVersion.current) {
      setHasAnswer(false)
      setCheckLamp(null)
      setCheckAnnouncement('')
    }
  }
  return <section className="panel task-panel"><TaskHeading eyebrow="ZUGRIFFSPRÜFUNG" title="Zugriff abfragen" onRefresh={onRefresh} loading={status === 'loading'} /><form className="query-form" onSubmit={event => void submit(event)}>
    <div className="query-layout">
      <div className="query-question"><OptionGroup label="Fragestellung" name="queryKind" value={operation} onChange={value => { setOperation(value as QueryKind); invalidateAnswer() }} options={queryKinds.map(item => ({ value: item.id, label: item.label }))} stacked /><div className={operation === 'check' ? 'query-submit-row has-lamp' : 'query-submit-row'}><button className="button-primary" disabled={busy || !ready || !complete}>{busy ? 'Abfrage läuft …' : 'Abfrage ausführen'}</button>{operation === 'check' && <span key={checkLamp?.generation ?? 'idle'} className={`query-check-lamp${checkLamp ? ` ${checkLamp.allowed ? 'allowed' : 'denied'}` : ''}`} aria-hidden="true" />}</div></div>
      <div className="query-inputs" aria-label="Benötigte Angaben">
        {definition.needs.includes('subject') && <div className="query-input-group"><SelectField label="Benutzer oder Gruppe" listLabel="Benutzer oder Gruppe Treffer" name="subjectId" items={subjects.map(item => ({ id: item.id, type: item.type, label: item.label }))} disabled={status !== 'ready' || subjects.length === 0} required value={subjectSelection} onValueChange={value => { setSubjectSelection(value); invalidateAnswer() }} query={subjectSearch} onQueryChange={value => { setSubjectSearch(value); setSubjectSelection(''); invalidateAnswer() }} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>}
        {needsTarget && <div className="query-input-group"><SelectField label="Abgesichertes Objekt" listLabel="Abgesichertes Objekt Treffer" name="targetId" items={references.objects.map((item, index) => ({ id: item.id, label: `${catalogObjectLabel(item, index)} (${item.typeId === 'demo.document' ? 'Dokument' : 'Systemobjekt'})`, type: item.typeId }))} disabled={status !== 'ready' || references.objects.length === 0} required value={targetId} onValueChange={chooseTarget} query={targetSearch} onQueryChange={value => { setTargetSearch(value); setTargetId(''); invalidateAnswer(); void loadAllowedAuthorities('') }} searchable listMode optionValue={item => `${item.type}|${item.id}`} />
          {targetId && allowedAuthorityStatus === 'loading' && <Loading label="Zulässige Rechte und Rollen werden geladen …" />}
          {targetId && allowedAuthorityStatus === 'error' && <p className="alert error" role="alert">Die für diesen Objekttyp zulässigen Rechte und Rollen konnten nicht geladen werden. Wählen Sie das Objekt erneut aus.</p>}
          {targetId && allowedAuthorityStatus === 'ready' && allowedAuthorities.length === 0 && <p className="inline-empty">Für diesen Objekttyp sind keine Rechte oder Rollen zur Abfrage freigegeben.</p>}
          {!targetId && <p className="field-help">Wählen Sie zuerst ein abgesichertes Objekt aus. Die passenden Rechte und Rollen erscheinen anschließend hier.</p>}
        </div>}
        {definition.needs.includes('authority') && (!needsTarget || allowedAuthorityStatus === 'ready' && allowedAuthorities.length > 0) && <div className="query-input-group"><SelectField label="Recht oder Rolle" listLabel="Recht oder Rolle Treffer" name="authorityId" items={targetAuthorities.map(item => ({ id: item.id, type: item.type, label: item.label }))} disabled={status !== 'ready' || targetAuthorities.length === 0 || needsTarget && !targetId} required value={authoritySelection} onValueChange={value => { setAuthoritySelection(value); invalidateAnswer() }} query={authoritySearch} onQueryChange={value => { setAuthoritySearch(value); setAuthoritySelection(''); invalidateAnswer() }} searchable listMode optionValue={item => `${item.type}|${item.id}`} /></div>}
        {status === 'error' ? <LoadError onRetry={onRefresh} /> : status === 'loading' ? <Loading /> : null}
        {status === 'ready' && !ready && (!needsTarget || !targetId || allowedAuthorityStatus === 'ready' && allowedAuthorities.length > 0) && <p className="field-help">Für diese Fragestellung fehlen noch passende Referenzen.</p>}
      </div>
    </div>
  </form><span className="query-announcement" role="status" aria-live="polite">{operation === 'check' ? checkAnnouncement : ''}</span>{hasAnswer && operation === 'check' && <span className="query-result-announcement" aria-hidden="true">{checkAnnouncement}</span>}{hasAnswer && operation !== 'check' && <QueryResult operation={operation} answer={answer} references={references} />}</section>
}

function QueryResult({ operation, answer, references }: { operation: QueryKind; answer: unknown; references: ReferenceData }) {
  if (operation === 'check') {
    return null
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
  return <section className="panel task-panel"><TaskHeading eyebrow="DEMO-OBJEKTE" title="Einzelaktion ausführen" onRefresh={onRefresh} loading={status === 'loading'} /><p className="muted">Der Katalog zeigt mögliche Objekte, nicht ihren aktuellen Registrierungsstatus.</p>{status === 'error' ? <LoadError onRetry={onRefresh} /> : status === 'loading' ? <Loading /> : references.objects.length === 0 ? <p className="inline-empty">Der Katalog enthält keine auswählbaren Demo-Objekte.</p> : <><div className="object-selection"><label htmlFor="demo-object-selection">Demo-Objekt</label><select id="demo-object-selection" name="demoObject" value={selectedId} onChange={event => setSelectedId(event.target.value)}><option value="">Demo-Objekt auswählen</option>{references.objects.map((item, index) => <option key={`${item.typeId}-${item.id}`} value={item.id}>{catalogObjectLabel(item, index)} ({item.typeId === 'demo.document' ? 'Dokument' : 'Systemobjekt'})</option>)}</select></div><div className="action-row object-actions"><button className="button-primary" onClick={() => void act('register')} disabled={busy || !selected}>{busy ? 'Aktion läuft …' : 'Objekt registrieren'}</button><button className="button-secondary" onClick={() => void act('unregister')} disabled={busy || !selected}>Abmeldeversuch starten</button></div></>}</section>
}

type AuditEvent = { timestamp: number; principal: string | null; action: string; target: string; outcome: string }
type AuditPage = { items: AuditEvent[]; nextCursor: string | null }

function AuditHistoryTask({ api }: { api: Api }) {
  const [events, setEvents] = useState<AuditEvent[]>([])
  const [nextCursor, setNextCursor] = useState<string | null>(null)
  const [status, setStatus] = useState<Status>('loading')
  const [loadingMore, setLoadingMore] = useState(false)
  const [initialError, setInitialError] = useState(false)
  const [moreError, setMoreError] = useState(false)
  const [announcement, setAnnouncement] = useState('')
  const requestLock = useRef(false)
  const mounted = useRef(true)

  useEffect(() => {
    mounted.current = true
    void loadPage()
    return () => { mounted.current = false }
  }, [])

  async function loadPage(cursor?: string) {
    if (requestLock.current) return
    requestLock.current = true
    if (cursor === undefined) {
      setStatus('loading')
      setInitialError(false)
    } else {
      setLoadingMore(true)
      setMoreError(false)
      setAnnouncement('Weitere Aktivitäten werden geladen.')
    }
    try {
      const query = cursor === undefined ? '' : `?${new URLSearchParams({ cursor }).toString()}`
      const page = await api.request<AuditPage>(`/audit-events${query}`)
      if (!mounted.current) return
      setEvents(current => cursor === undefined ? page.items : [...current, ...page.items])
      setNextCursor(page.nextCursor)
      setStatus('ready')
      setLoadingMore(false)
      setMoreError(false)
      setInitialError(false)
      setAnnouncement(page.items.length === 0 && cursor === undefined
        ? 'Keine protokollierten Aktivitäten vorhanden.'
        : page.nextCursor === null
          ? `${formatAuditLoadCount(page.items.length, cursor !== undefined)} geladen. Ende des Verlaufs erreicht.`
          : `${formatAuditLoadCount(page.items.length, cursor !== undefined)} geladen.`)
    } catch {
      if (!mounted.current) return
      if (cursor === undefined) {
        setStatus('error')
        setInitialError(true)
        setAnnouncement('Der Verlauf konnte nicht geladen werden.')
      } else {
        setMoreError(true)
        setAnnouncement('Weitere Aktivitäten konnten nicht geladen werden.')
      }
    } finally {
      requestLock.current = false
      if (mounted.current) setLoadingMore(false)
    }
  }

  return <section className="panel task-panel audit-history">
    <p className="muted audit-history-description">Hier sehen Sie protokollierte Aktivitäten der aktuellen Laufzeit. Der Verlauf enthält keine Vorher-/Nachher-Diffs und es wird keine Vollständigkeit zugesagt.</p>
    {status === 'loading' && <p className="loading" role="status" aria-live="polite">Änderungshistorie wird geladen …</p>}
    {initialError && <div className="load-error"><p role="alert">Die Änderungshistorie konnte nicht geladen werden.</p><button className="button-secondary" onClick={() => void loadPage()}>Erneut versuchen</button></div>}
    {status === 'ready' && events.length === 0 && <p className="inline-empty">Es gibt keine protokollierten Aktivitäten aus der aktuellen Laufzeit.</p>}
    {(nextCursor !== null || loadingMore || status === 'ready' && events.length > 0) && <div className="audit-history-more">
      <button className="button-secondary" disabled={loadingMore || nextCursor === null} onClick={() => nextCursor !== null && void loadPage(nextCursor)}>{loadingMore ? 'Weitere Aktivitäten werden geladen …' : moreError ? 'Erneut versuchen' : nextCursor === null ? 'Ende des Verlaufs erreicht' : 'Mehr laden'}</button>
      {moreError && <p className="alert error" role="alert">Weitere Aktivitäten konnten nicht geladen werden. Die bisher geladenen Aktivitäten bleiben erhalten.</p>}
    </div>}
    {events.length > 0 && <ol className="audit-event-list">{events.map((event, index) => <li className="audit-event" key={index}>
      <time dateTime={new Date(event.timestamp).toISOString()}>{formatAuditTimestamp(event.timestamp)}</time>
      <dl><div><dt>Person</dt><dd>{event.principal ?? 'Nicht angegeben'}</dd></div><div><dt>Aktion</dt><dd>{event.action}</dd></div><div><dt>Ziel</dt><dd>{event.target}</dd></div><div><dt>Ergebnis</dt><dd>{event.outcome}</dd></div></dl>
    </li>)}</ol>}
    <p className="audit-history-announcement" role="status" aria-live="polite">{announcement}</p>
  </section>
}

function formatAuditTimestamp(timestamp: number): string {
  return new Intl.DateTimeFormat('de-DE', { dateStyle: 'medium', timeStyle: 'medium' }).format(new Date(timestamp))
}

function formatAuditLoadCount(count: number, additional: boolean): string {
  return `${count} ${additional ? 'weitere ' : ''}${count === 1 ? 'Aktivität' : 'Aktivitäten'}`
}

function catalogObjectLabel(item: CatalogItem, index: number): string {
  const typeName = item.typeId.split(/[.$]/).at(-1)
  const isTechnicalTypeName = item.label === item.typeId || item.label === typeName
  return isTechnicalTypeName ? `Katalogeintrag ${index + 1}` : item.label
}

function catalogObjectReference(objects: CatalogItem[], id?: number, typeId?: string): string {
  const index = objects.findIndex(object => object.id === id && (!typeId || object.typeId === typeId))
  return index < 0 ? 'Abgesichertes Objekt' : catalogObjectLabel(objects[index], index)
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

function locationFromHash(hash: string, fallbackKind: RecordKind): AppLocation | undefined {
  const [head, sub] = hash.replace(/^#/, '').split('/')
  const section = legacySections.get(head) ?? navigation.find(item => item.id === head)?.id
  if (!section) return undefined
  const recordKind = section === 'masterdata' ? recordKinds.find(item => item.id === sub)?.id ?? 'users' : fallbackKind
  return { section, recordKind }
}

function addressFor(location: AppLocation): string {
  return location.section === 'masterdata' ? `masterdata/${location.recordKind}` : location.section
}

function isAssignmentSection(section: Section): section is 'group-members' | 'role-contents' {
  return section === 'group-members' || section === 'role-contents'
}

function ConfirmDialog({ title, description, confirmLabel, busy, error, onCancel, onConfirm }: { title: string; description: string; confirmLabel: string; busy: boolean; error?: string; onCancel: () => void; onConfirm: () => void }) {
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
  return <div className="dialog-backdrop"><section className="dialog" role="dialog" aria-modal="true" aria-labelledby="confirm-title" aria-describedby="confirm-description" aria-busy={busy} tabIndex={-1} ref={dialogRef}><p className="eyebrow">BESTÄTIGUNG ERFORDERLICH</p><h2 id="confirm-title">{title}</h2><p id="confirm-description">{description}</p>{error && <Feedback kind="error">{error}</Feedback>}<div className="dialog-actions"><button className="button-secondary" onClick={onCancel} disabled={busy}>Abbrechen</button><button className="button-danger" onClick={onConfirm} disabled={busy}>{confirmLabel}</button></div></section></div>
}

type TaskProps = { api: Api; references: ReferenceData; status: Status; busy: boolean; run: (action: () => Promise<void>, success?: string, onError?: (description: string) => void) => Promise<boolean>; onRefresh: () => void }
function TaskHeading({ eyebrow, title, onRefresh, loading }: { eyebrow: string; title: string; onRefresh: () => void; loading: boolean }) { return <div className="section-heading"><div><p className="eyebrow">{eyebrow}</p><h2>{title}</h2></div><button className="button-quiet" onClick={onRefresh} disabled={loading}>Daten aktualisieren</button></div> }
function ListState({ status, count, kind, onRetry }: { status: Status; count: number; kind: RecordKind; onRetry: () => void }) { if (status === 'loading' || status === 'idle') return <Loading label="Einträge werden geladen …" />; if (status === 'error') return <LoadError onRetry={onRetry} />; if (count === 0) return <p className="inline-empty">Noch keine Einträge vorhanden. Sie können {newObjectName(kind, true)} anlegen.</p>; return null }
function Loading({ label = 'Daten werden geladen …' }: { label?: string }) { return <p className="loading" role="status" aria-live="polite">{label}</p> }
function LoadError({ onRetry }: { onRetry: () => void }) { return <div className="load-error"><p role="alert">Die Daten konnten nicht geladen werden.</p><button className="button-secondary" onClick={onRetry}>Erneut versuchen</button></div> }
function Feedback({ kind, children }: { kind: 'error' | 'success'; children: ReactNode }) { return <p className={`alert ${kind}`} role={kind === 'error' ? 'alert' : 'status'}>{children}</p> }
function Notice() { return <div className="notice"><span className="notice-icon" aria-hidden="true">i</span><p><strong>Lokale Sicherheitsdemo · Änderungen werden nicht dauerhaft gespeichert.</strong> Entscheidungen und Daten werden lokal verwaltet. Beim Beenden oder Zurücksetzen gehen alle Änderungen verloren. Nicht für echte oder vertrauliche Daten verwenden.</p></div> }

function asEntityList(value: unknown): Entity[] { return readList(value) as Entity[] }
function isCurrentRecordLoad(version: number, kind: RecordKind, currentVersion: number, context: { section: Section; recordKind: RecordKind }): boolean {
  return version === currentVersion && context.section === 'masterdata' && context.recordKind === kind
}
function readList(value: unknown): Record<string, unknown>[] { if (Array.isArray(value)) return value.filter(isRecord); if (isRecord(value) && Array.isArray(value.items)) return value.items.filter(isRecord); return value && isRecord(value) ? [value] : [] }
function isRecord(value: unknown): value is Record<string, unknown> { return Boolean(value && typeof value === 'object') }
function readNumber(value: unknown): number | undefined { if (typeof value === 'number' && Number.isFinite(value)) return value; if (isRecord(value) && typeof value.value === 'number') return value.value; return undefined }
function splitSelection(selection: string): { type: string; id: string } { const separator = selection.indexOf('|'); return separator < 0 ? { type: '', id: '' } : { type: selection.slice(0, separator), id: selection.slice(separator + 1) } }
function entityName(kind: string, item: Entity): string { return String(item.name ?? item.username ?? item.label ?? (kind === 'objects' ? 'Demo-Objekt' : 'Unbenannter Eintrag')) }
function singularRecordName(kind: RecordKind): string { return kind === 'users' ? 'Benutzer' : kind === 'groups' ? 'Gruppe' : kind === 'rights' ? 'Recht' : 'Rolle' }
function newObjectName(kind: RecordKind, accusative = false): string {
  if (kind === 'users') return accusative ? 'einen neuen Benutzer' : 'Neuer Benutzer'
  if (kind === 'rights') return accusative ? 'ein neues Recht' : 'Neues Recht'
  return accusative ? `eine neue ${singularRecordName(kind)}` : `Neue ${singularRecordName(kind)}`
}
function entityLabel(kind: string, item: Entity): string { return `${recordKinds.find(entry => entry.id === kind) ? singularRecordName(kind as RecordKind) : 'Eintrag'}: ${entityName(kind, item)}` }
function RecordDescription({ kind, item }: { kind: RecordKind; item: Entity }) {
  if (kind === 'groups' && Array.isArray(item.members)) return <p className="record-description">{item.members.length} Mitglieder</p>
  if (kind === 'roles' && Array.isArray(item.containedRights)) return <p className="record-description">{item.containedRights.length} enthaltene Rechte oder Rollen</p>
  return null
}
function optionsFor(kind: RecordKind, items: Entity[]): EntityOption[] { return items.flatMap(item => { const id = readNumber(item.id); const label = entityName(kind, item); return id === undefined || label === 'Unbenannter Eintrag' ? [] : [{ id, type: kind === 'users' ? 'USER' : kind === 'groups' ? 'GROUP' : kind === 'rights' ? 'RIGHT' : 'ROLE', label }] }) }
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
  const objectName = catalogObjectReference(refs.objects, objectId, objectTypeId)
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
    return catalogObjectReference(refs.objects, id, typeId)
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
