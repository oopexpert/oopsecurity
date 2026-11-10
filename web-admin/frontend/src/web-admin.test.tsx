import { beforeEach, describe, expect, it, vi } from 'vitest'
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { Api } from './api'
import { App } from './web-admin'

function getMasterdataTab(name: string) {
  return screen.getByRole('tab', { name: new RegExp(`^${name}(?: \\(\\d+\\))?$`) })
}

describe('Security Web Admin interactions', () => {
  beforeEach(() => {
    cleanup()
    vi.restoreAllMocks()
    localStorage.clear()
    sessionStorage.clear()
    window.history.replaceState(null, '', '/')
  })

  it('authenticates, enforces first password change, and shows named records without identifiers or payloads', async () => {
    let authenticated = false
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: null })
      if (path.endsWith('/auth/bootstrap')) return response({ csrfToken: 'bootstrap' })
      if (path.endsWith('/auth/login')) { authenticated = true; return response({ login: { username: 'security_admin', userId: 1 }, csrfToken: 'session' }) }
      if (path.endsWith('/users/1')) return authenticated ? response({ error: { code: 'PASSWORD_CHANGE_REQUIRED', message: 'text not used for detection' } }, 403) : response({ error: { message: 'Bitte melden Sie sich an.' } }, 401)
      if (path.endsWith('/auth/password')) return response(undefined, 204)
      if (path.endsWith('/users')) return response([{ id: { value: 1 }, name: 'security_admin' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.change(await screen.findByLabelText('Passwort'), { target: { value: 'initial-password' } })
    fireEvent.click(screen.getByRole('button', { name: 'Anmelden' }))
    expect(await screen.findByText('Passwortwechsel erforderlich')).toBeInTheDocument()
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: 'Passwortwechsel erforderlich' }))
    expect(screen.queryByText('Anmeldung erfolgreich.')).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText(/Aktuelles Passwort/), { target: { value: 'initial-password' } })
    fireEvent.change(screen.getByLabelText(/Neues Passwort/), { target: { value: 'new-password-123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Passwort ändern' }))
    expect(await screen.findByText('security_admin')).toBeInTheDocument()
    expect(screen.queryByText('Benutzerkonto')).not.toBeInTheDocument()
    expect(screen.queryByText(/\bID\s*1\b/)).not.toBeInTheDocument()
    expect(document.body.textContent).not.toContain('"password"')
  })

  it('moves focus to the main heading after a successful login without a success banner', async () => {
    let authenticated = false
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: null })
      if (path.endsWith('/auth/bootstrap')) return response({ csrfToken: 'bootstrap' })
      if (path.endsWith('/auth/login')) { authenticated = true; return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' }) }
      if (path.endsWith('/users/1')) return authenticated ? response({ id: 1 }) : response({ error: { message: 'Bitte melden Sie sich an.' } }, 401)
      if (path.endsWith('/users')) return response([{ id: 1, name: 'admin' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.change(await screen.findByLabelText('Passwort'), { target: { value: 'valid-password' } })
    fireEvent.click(screen.getByRole('button', { name: 'Anmelden' }))

    const heading = await screen.findByRole('heading', { name: 'Stammdaten' })
    await waitFor(() => expect(document.activeElement).toBe(heading))
    expect(screen.queryByText('Anmeldung erfolgreich.')).not.toBeInTheDocument()
  })

  it('keeps reset in Administration, requires targeted confirmation, restores focus and does not store authentication in browser storage', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => String(input).endsWith('/auth/current')
      ? response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      : String(input).endsWith('/users/1') ? response({ id: 1 }) : String(input).endsWith('/admin/reset') ? response({ operationId: 'id', status: 'PENDING' }, 202) : String(input).endsWith('/admin/reset/id') ? response({ status: 'COMPLETED' }) : response([]))
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    expect(await screen.findByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
    expect(screen.queryByRole('contentinfo')).not.toBeInTheDocument()
    expect(screen.getByText(/Nur lokal · Änderungen gelten bis zum Beenden; dann gehen alle Änderungen verloren\./)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Zustand zurücksetzen' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Administration' }))
    expect(await screen.findByRole('heading', { name: 'Demo-Zustand zurücksetzen' })).toBeInTheDocument()
    expect(screen.getByText(/Beim Zurücksetzen werden alle Demo-Daten und Sitzungen verworfen/)).toBeInTheDocument()
    const resetButton = await screen.findByRole('button', { name: 'Zustand zurücksetzen' })
    resetButton.focus()
    fireEvent.click(resetButton)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(screen.getByRole('dialog')).toHaveTextContent('Alle Demo-Daten und Sitzungen werden verworfen')
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/admin/reset'))).toBe(false)
    fireEvent.keyDown(document, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(document.activeElement).toBe(resetButton)
    fireEvent.click(resetButton)
    fireEvent.click(screen.getByRole('button', { name: 'Bestätigen und zurücksetzen' }))
    await waitFor(() => expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/admin/reset'))).toBe(true))
    expect(localStorage.length).toBe(0)
    expect(sessionStorage.length).toBe(0)
  })

  it('preserves authenticated CSRF and same-origin contracts when creating a record', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      if (String(input).endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (String(input).endsWith('/users/1')) return response({ id: 1 })
      if (String(input).endsWith('/groups') && init?.method === 'POST') return response([], 201)
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByRole('button', { name: 'Neu anlegen' })
    fireEvent.click(getMasterdataTab('Gruppen'))
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    fireEvent.change(screen.getByLabelText(/Name/), { target: { value: 'Evaluators' } })
    fireEvent.click(screen.getByRole('button', { name: 'Gruppe anlegen' }))
    await waitFor(() => expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/groups') && call[1]?.method === 'POST')).toBe(true))
    const createCall = fetchMock.mock.calls.find(call => String(call[0]).endsWith('/groups') && call[1]?.method === 'POST')!
    const init = createCall[1] as RequestInit
    expect((init.headers as Record<string, string>)['X-CSRF-Token']).toBe('session')
    expect(init.credentials).toBe('same-origin')
  })

  it('returns to the record list after cancelling or saving a creation form', async () => {
    let groups: { id: number; name: string }[] = []
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups') && init?.method === 'POST') {
        groups = [{ id: 3, name: 'Evaluators' }]
        return response(groups, 201)
      }
      if (path.endsWith('/groups')) return response(groups)
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByRole('button', { name: 'Neu anlegen' })
    expect(screen.queryByRole('button', { name: 'Einträge ansehen' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
    expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Benutzer anlegen' })).not.toBeInTheDocument()

    fireEvent.click(getMasterdataTab('Gruppen'))
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    fireEvent.change(screen.getByLabelText(/Name/), { target: { value: 'Evaluators' } })
    fireEvent.click(screen.getByRole('button', { name: 'Gruppe anlegen' }))
    expect(await screen.findByText('Evaluators')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Gruppe anlegen' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Einträge ansehen' })).not.toBeInTheDocument()
  })

  it('discards unsaved edits and asks a targeted confirmation before deleting a record', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users/11') && init?.method === 'DELETE') return response(undefined, 204)
      if (path.endsWith('/users')) return response([{ id: { value: 11 }, name: 'Alice Demo' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    expect(await screen.findByText('Alice Demo')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }))
    fireEvent.change(screen.getByLabelText('Benutzername'), { target: { value: 'Unsaved name' } })
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
    expect(screen.getByText('Alice Demo')).toBeInTheDocument()
    expect(fetchMock.mock.calls.some(call => call[1]?.method === 'PUT')).toBe(false)

    fireEvent.click(screen.getByRole('button', { name: 'Löschen' }))
    expect(screen.getByRole('dialog')).toHaveTextContent('Benutzer: Alice Demo')
    expect(screen.getByRole('dialog')).toHaveTextContent('wird dauerhaft')
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
    expect(fetchMock.mock.calls.some(call => call[1]?.method === 'DELETE')).toBe(false)
    fireEvent.click(screen.getByRole('button', { name: 'Löschen' }))
    fireEvent.click(screen.getByRole('button', { name: 'Eintrag löschen' }))
    await waitFor(() => expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/users/11') && call[1]?.method === 'DELETE')).toBe(true))
  })

  it('submits a percent-containing password as a JSON string when updating own account', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) {
        return init?.method === 'PUT'
          ? response({ id: 1, name: 'admin' })
          : response([{ id: 1, name: 'admin' }])
      }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByText('admin', { selector: 'strong' })
    fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }))
    const password = 'Fixture-Percent%42'
    fireEvent.change(screen.getByLabelText('Neues Passwort (optional)'), { target: { value: password } })
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }))

    expect(await screen.findByText('Änderungen wurden gespeichert.')).toBeInTheDocument()
    const updateCall = fetchMock.mock.calls.find(call => String(call[0]).endsWith('/users/1') && call[1]?.method === 'PUT')!
    expect(JSON.parse((updateCall[1] as RequestInit).body as string)).toEqual({ username: 'admin', newPassword: password })
    expect(document.body.textContent).not.toContain(password)
  })

  it('associates inline validation messages with invalid creation fields', async () => {
    const createRequest = vi.fn()
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => String(input).endsWith('/auth/current')
      ? response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      : String(input).endsWith('/users/1') ? response({ id: 1 }) : String(input).endsWith('/users') ? (init?.method === 'POST' ? (createRequest(), response([], 201)) : response([], 200)) : response([]))
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByRole('button', { name: 'Neu anlegen' })
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    const name = screen.getByLabelText(/Benutzername/)
    const password = screen.getByLabelText(/Initialpasswort/)
    fireEvent.invalid(name)
    fireEvent.invalid(password)
    expect(await screen.findByText('Bitte einen Benutzernamen eingeben.')).toBeInTheDocument()
    expect(screen.getByText('Bitte ein Initialpasswort mit mindestens 8 Zeichen eingeben.')).toBeInTheDocument()
    expect(name).toHaveAttribute('aria-invalid', 'true')
    expect(password).toHaveAttribute('aria-invalid', 'true')
    expect(createRequest).not.toHaveBeenCalled()
  })

  it.each(['create', 'edit'] as const)('restores task navigation and protects unsaved %s input on browser Back', async formMode => {
    window.history.replaceState(null, '', '/#group-members')
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 11, name: 'Alice Demo' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    expect(await screen.findByRole('heading', { name: 'Gruppenmitglieder' })).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Stammdaten' }))
    expect(window.location.hash).toBe('#masterdata/users')
    if (formMode === 'create') fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    else fireEvent.click(await screen.findByRole('button', { name: 'Bearbeiten' }))
    const unsavedValue = formMode === 'create' ? 'Unsaved user' : 'Unsaved edit'
    fireEvent.change(screen.getByLabelText(/Benutzername/), { target: { value: unsavedValue } })
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    window.history.back()

    await waitFor(() => expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('Nicht gespeicherte Eingaben')))
    expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
    expect(screen.getByDisplayValue(unsavedValue)).toBeInTheDocument()
    await waitFor(() => expect(window.location.hash).toBe('#masterdata/users'))
  })

  it.each(['create', 'edit'] as const)('confirms browser Back and discards unsaved %s input', async formMode => {
    window.history.replaceState(null, '', '/#group-members')
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 11, name: 'Alice Demo' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    expect(await screen.findByRole('heading', { name: 'Gruppenmitglieder' })).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Stammdaten' }))
    expect(window.location.hash).toBe('#masterdata/users')
    if (formMode === 'create') fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    else fireEvent.click(await screen.findByRole('button', { name: 'Bearbeiten' }))
    const unsavedValue = formMode === 'create' ? 'Discarded new user' : 'Discarded edit'
    fireEvent.change(screen.getByLabelText(/Benutzername/), { target: { value: unsavedValue } })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    window.history.back()

    await waitFor(() => expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('Nicht gespeicherte Eingaben')))
    await waitFor(() => expect(window.location.hash).toBe('#group-members'))
    expect(screen.getByRole('heading', { name: 'Gruppenmitglieder' })).toBeInTheDocument()
    expect(screen.queryByDisplayValue(unsavedValue)).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Benutzer anlegen' })).not.toBeInTheDocument()
  })

  it('keeps the edit field required without changing its accessible label', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 11, name: 'Alice Demo' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByText('Alice Demo')
    fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }))

    expect(screen.getByLabelText(/Benutzername/)).toBeRequired()
  })

  it('uses named references for grants and scoped checks, and renders answers without raw JSON', async () => {
    const refs = {
      users: [{ id: { value: 7 }, name: 'Alice Demo' }], groups: [{ id: { value: 8 }, name: 'Redaktion' }],
      rights: [{ id: { value: 9 }, name: 'Dokument lesen' }], roles: [{ id: { value: 10 }, name: 'Prüfteam' }],
    }
    let allowed = false
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response(refs.users)
      if (path.endsWith('/groups')) return response(refs.groups)
      if (path.endsWith('/rights')) return response(refs.rights)
      if (path.endsWith('/roles')) return response(refs.roles)
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Demo-Dokument 1' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      if (path.includes('/permissions/check?')) return response({ allowed })
      if (path.endsWith('/permissions') && init?.method === 'POST') return response({ id: { value: 22 } }, 201)
      if (path.includes('/permissions?')) return response([{ id: { value: 22 }, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: { id: 1, typeId: 'demo.document' } } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))
    await screen.findByRole('searchbox', { name: 'Benutzer oder Gruppe' })
    expect(screen.getAllByRole('option', { name: 'Alice Demo (Benutzer)' })).not.toHaveLength(0)
    expect(screen.queryByRole('option', { name: /7|9/ })).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    expect(await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    fireEvent.click(screen.getByRole('button', { name: 'Berechtigung erteilen' }))
    await screen.findByText('Berechtigung wurde erteilt.')
    const grantCall = fetchMock.mock.calls.find(call => String(call[0]).endsWith('/permissions') && call[1]?.method === 'POST')!
    expect(JSON.parse((grantCall[1] as RequestInit).body as string)).toEqual({ subject: { type: 'USER', value: 7 }, authority: { type: 'RIGHT', value: 9 }, target: { typeId: 'demo.document', id: 1 } })

    fireEvent.click(screen.getByRole('button', { name: 'Zugriffe prüfen' }))
    await screen.findByRole('searchbox', { name: 'Benutzer oder Gruppe' })
    fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    fireEvent.click(await screen.findByRole('button', { name: 'Abfrage ausführen' }))
    expect(await screen.findByText('Zugriff nicht erlaubt', { selector: '.query-result-announcement' })).toBeInTheDocument()
    allowed = true
    fireEvent.click(screen.getByRole('button', { name: 'Abfrage ausführen' }))
    expect(await screen.findByText('Zugriff erlaubt', { selector: '.query-result-announcement' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('radio', { name: 'Welche direkten Berechtigungen hat der Benutzer oder die Gruppe?' }))
    fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.click(screen.getByRole('button', { name: 'Abfrage ausführen' }))
    expect(await screen.findByRole('listitem')).toHaveTextContent('Alice Demo · Dokument lesen · Demo-Dokument 1')
    expect(document.body.textContent).not.toContain('"subjectId"')
  })

  it('grants permissions using unified typed reference lists and refreshes the selected subject overview', async () => {
    let grantedBody: unknown
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 8, name: 'Redaktion' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/roles')) return response([{ id: 10, name: 'Prüfteam' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Dokument 1' }, { id: 1, typeId: 'de.oopexpert.security.domain.model.SecuritySystem', label: 'SecuritySystem' }] })
      if (path.includes('/secured-object-types/') && path.endsWith('/authorities')) return response([{ authorityId: { type: 'ROLE', value: 10 }, name: 'Prüfteam' }])
      if (path.endsWith('/permissions') && init?.method === 'POST') { grantedBody = JSON.parse(String(init.body)); return response({ id: 30 }, 201) }
      if (path.includes('/permissions?') && path.includes('subjectType=GROUP')) return response([{ id: 30, subjectId: { type: 'GROUP', value: 8 }, authorityId: { type: 'ROLE', value: 10 }, target: { id: { id: 1, typeId: 'de.oopexpert.security.domain.model.SecuritySystem' } } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))

    const subjectSearch = await screen.findByRole('searchbox', { name: 'Benutzer oder Gruppe' })
    fireEvent.change(subjectSearch, { target: { value: 'Redaktion' } })
    expect(screen.getByRole('option', { name: 'Redaktion (Gruppe)' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Alice Demo (Benutzer)' })).not.toBeInTheDocument()
    fireEvent.change(subjectSearch, { target: { value: '' } })
    fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'GROUP|8' } })
    fireEvent.change(screen.getByRole('searchbox', { name: 'Abgesichertes Objekt' }), { target: { value: 'Katalogeintrag 2' } })
    expect(screen.getByRole('option', { name: 'Katalogeintrag 2 (Systemobjekt)' })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'de.oopexpert.security.domain.model.SecuritySystem|1' } })
    expect(await screen.findByRole('searchbox', { name: 'Recht oder Rolle' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Prüfteam (Rolle)' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Dokument lesen (Recht)' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'ROLE|10' } })
    fireEvent.click(screen.getByRole('button', { name: 'Berechtigung erteilen' }))

    await screen.findByText('Berechtigung wurde erteilt.')
    expect(await screen.findByText(/Redaktion · Prüfteam · Katalogeintrag 2/)).toBeInTheDocument()
    expect(grantedBody).toEqual({ subject: { type: 'GROUP', value: 8 }, authority: { type: 'ROLE', value: 10 }, target: { typeId: 'de.oopexpert.security.domain.model.SecuritySystem', id: 1 } })
  })

  it('confirms removal of the selected permission, restores focus on cancel, and refreshes after the exact deletion', async () => {
    let deleteRequests = 0
    let overviewRequests = 0
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Personalakte' }] })
      if (path.includes('/permissions?')) {
        overviewRequests++
        return response(overviewRequests > 1 ? [] : [{ id: 22, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: { id: 1, typeId: 'demo.document' } } }])
      }
      if (path.endsWith('/permissions/22') && init?.method === 'DELETE') { deleteRequests++; return response(undefined, 204) }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))
    fireEvent.change(await screen.findByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    expect(await screen.findByText('Alice Demo · Dokument lesen · Personalakte')).toBeInTheDocument()

    const removeButton = screen.getByRole('button', { name: 'Berechtigung entfernen' })
    removeButton.focus()
    fireEvent.click(removeButton)
    expect(screen.getByRole('dialog')).toHaveTextContent('Alice Demo · Dokument lesen · Personalakte')
    expect(screen.getByRole('dialog')).toHaveTextContent('wird dauerhaft entfernt')
    expect(screen.getByRole('dialog')).toHaveTextContent('Der Zugriff für diese Zuordnung entfällt')
    expect(deleteRequests).toBe(0)
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
    expect(deleteRequests).toBe(0)
    expect(document.activeElement).toBe(removeButton)

    fireEvent.click(removeButton)
    fireEvent.click(screen.getByRole('button', { name: 'Endgültig entfernen' }))
    await waitFor(() => expect(deleteRequests).toBe(1))
    expect(fetchMock.mock.calls.find(call => call[1]?.method === 'DELETE')?.[0]).toBe('/api/v1/permissions/22')
    expect(await screen.findByText('Berechtigung wurde entfernt.')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('Für diese Auswahl sind keine Berechtigungen vorhanden.')).toBeInTheDocument())
    expect(overviewRequests).toBe(2)
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: 'Berechtigungen für einen Benutzer oder eine Gruppe' }))
  })

  it('prevents duplicate permission deletion requests while the confirmation mutation is busy', async () => {
    let resolveDelete: ((value: Response) => void) | undefined
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Personalakte' }] })
      if (path.includes('/permissions?')) return response([{ id: 22, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: { id: 1, typeId: 'demo.document' } } }])
      if (path.endsWith('/permissions/22') && init?.method === 'DELETE') return new Promise<Response>(resolve => { resolveDelete = resolve })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))
    fireEvent.change(await screen.findByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    const removeButton = await screen.findByRole('button', { name: 'Berechtigung entfernen' })
    fireEvent.click(removeButton)
    const confirmButton = screen.getByRole('button', { name: 'Endgültig entfernen' })
    fireEvent.click(confirmButton)
    fireEvent.click(confirmButton)
    await waitFor(() => expect(fetchMock.mock.calls.filter(call => call[1]?.method === 'DELETE')).toHaveLength(1))
    expect(screen.getByRole('dialog')).toHaveAttribute('aria-busy', 'true')
    await act(async () => { resolveDelete?.(response(undefined, 204)) })
  })

  it('keeps permission removal errors visible in the open confirmation dialog', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Personalakte' }] })
      if (path.includes('/permissions?')) return response([{ id: 22, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: { id: 1, typeId: 'demo.document' } } }])
      if (path.endsWith('/permissions/22') && init?.method === 'DELETE') return response({ error: { code: 'ACCESS_DENIED' } }, 403)
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))
    fireEvent.change(await screen.findByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigung entfernen' }))
    fireEvent.click(screen.getByRole('button', { name: 'Endgültig entfernen' }))

    expect(await screen.findByRole('dialog')).toHaveTextContent('Sie sind angemeldet, haben für diese Änderung aber keine ausreichende Berechtigung.')
    expect(screen.getByRole('button', { name: 'Abbrechen' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Endgültig entfernen' })).toBeEnabled()
  })

  it('shows only the references needed for the selected query and filters each list as the user types', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }, { id: 8, name: 'Bob Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }, { id: 10, name: 'Dokument ändern' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Personalakte' }, { id: 2, typeId: 'demo.document', label: 'Rechnung' }, { id: 1, typeId: 'de.oopexpert.security.domain.model.SecuritySystem', label: 'SecuritySystem' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))

    expect(await screen.findByRole('searchbox', { name: 'Benutzer oder Gruppe' })).toBeInTheDocument()
    expect(screen.queryByRole('searchbox', { name: 'Recht oder Rolle' })).not.toBeInTheDocument()
    expect(screen.getByRole('searchbox', { name: 'Abgesichertes Objekt' })).toBeInTheDocument()
    expect(screen.queryByText('Berechtigung auswählen')).not.toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Katalogeintrag 3 (Systemobjekt)' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Personalakte (Dokument)' })).toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: 'Fragestellung' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByRole('searchbox', { name: 'Benutzer oder Gruppe' }), { target: { value: 'alice' } })
    expect(screen.getByRole('option', { name: 'Alice Demo (Benutzer)' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Bob Demo' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    expect(await screen.findByRole('searchbox', { name: 'Recht oder Rolle' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Dokument lesen (Recht)' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Dokument ändern (Recht)' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('radio', { name: 'Welche direkten Berechtigungen hat der Benutzer oder die Gruppe?' }))
    expect(screen.getByRole('searchbox', { name: 'Benutzer oder Gruppe' })).toBeInTheDocument()
    expect(screen.queryByRole('searchbox', { name: 'Recht oder Rolle' })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Abgesichertes Objekt')).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('radio', { name: 'Für welche Demo-Objekte ist der Zugriff erlaubt?' }))
    expect(screen.getByRole('searchbox', { name: 'Recht oder Rolle' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Abgesichertes Objekt')).not.toBeInTheDocument()
    expect(fetchMock.mock.calls.filter(call => String(call[0]).includes('/secured-object-types/')).map(call => String(call[0]))).toEqual([
      expect.stringContaining('/secured-object-types/demo.document/authorities'),
    ])
    expect(screen.getByRole('button', { name: 'Abfrage ausführen' })).toBeInTheDocument()
  })

  it('shows a fixed, screen-reader-only access lamp and restarts it for repeated successful answers', async () => {
    let allowed = true
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Dokument 1' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      if (path.includes('/permissions/check?')) return response({ allowed })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))

    const button = screen.getByRole('button', { name: 'Abfrage ausführen' })
    await waitFor(() => expect(screen.getByLabelText('Abgesichertes Objekt Treffer')).toBeEnabled())
    const initialLamp = document.querySelector('.query-check-lamp')
    expect(initialLamp).toHaveAttribute('aria-hidden', 'true')
    expect(initialLamp).not.toHaveClass('allowed', 'denied')
    expect(button).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    expect(button).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    expect(await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    expect(button).toBeEnabled()

    fireEvent.click(button)
    expect(await screen.findByText('Zugriff erlaubt', { selector: '.query-result-announcement' })).toBeInTheDocument()
    const firstSuccessLamp = document.querySelector('.query-check-lamp')
    expect(firstSuccessLamp).toHaveClass('allowed')
    expect(firstSuccessLamp).not.toHaveClass('denied')
    expect(firstSuccessLamp).toBeInTheDocument()
    expect(document.querySelector('.query-announcement')).toHaveAttribute('aria-live', 'polite')

    fireEvent.click(button)
    expect(await screen.findByText('Zugriff erlaubt', { selector: '.query-result-announcement' })).toBeInTheDocument()
    const repeatedSuccessLamp = document.querySelector('.query-check-lamp')
    expect(repeatedSuccessLamp).toHaveClass('allowed')
    expect(repeatedSuccessLamp).not.toBe(firstSuccessLamp)

    allowed = false
    fireEvent.click(button)
    expect(await screen.findByText('Zugriff nicht erlaubt', { selector: '.query-result-announcement' })).toBeInTheDocument()
    expect(document.querySelector('.query-check-lamp')).toHaveClass('denied')
    expect(document.querySelector('.query-announcement')).toHaveTextContent('Zugriff nicht erlaubt')

    fireEvent.click(screen.getByRole('radio', { name: 'Besteht diese Berechtigung für das Ziel?' }))
    expect(document.querySelector('.query-check-lamp')).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('radio', { name: 'Ist der Zugriff erlaubt?' }))
    expect(document.querySelector('.query-check-lamp')).not.toHaveClass('allowed', 'denied')
  })

  it('does not light the access lamp when a check request fails', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Dokument 1' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      if (path.includes('/permissions/check?')) return response({ error: { code: 'INTERNAL_ERROR' } }, 500)
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))
    await waitFor(() => expect(screen.getByLabelText('Abgesichertes Objekt Treffer')).toBeEnabled())
    fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    fireEvent.click(screen.getByRole('button', { name: 'Abfrage ausführen' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Der Server konnte die Anfrage nicht abschließen.')
    expect(document.querySelector('.query-check-lamp')).not.toHaveClass('allowed', 'denied')
    expect(document.querySelector('.query-announcement')).toBeEmptyDOMElement()
  })

  it('keeps target and its dependent authority in stable order with independent field readiness', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Dokument 1' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))

    const subject = await screen.findByLabelText('Benutzer oder Gruppe Treffer')
    const target = screen.getByLabelText('Abgesichertes Objekt Treffer')
    const queryButton = screen.getByRole('button', { name: 'Abfrage ausführen' })
    expect(subject).toBeEnabled()
    expect(target).toBeEnabled()
    expect(queryButton).toBeDisabled()
    fireEvent.change(subject, { target: { value: 'USER|7' } })
    fireEvent.change(target, { target: { value: 'demo.document|1' } })
    const objectField = target.closest('.query-input-group')
    expect(await screen.findByLabelText('Recht oder Rolle Treffer')).toBeInTheDocument()
    const authority = screen.getByLabelText('Recht oder Rolle Treffer')
    expect(objectField).not.toBeNull()
    expect(objectField!.compareDocumentPosition(authority.closest('.query-input-group')!).valueOf() & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(queryButton).toBeDisabled()
    fireEvent.change(authority, { target: { value: 'RIGHT|9' } })
    expect(queryButton).toBeEnabled()

    fireEvent.click(screen.getByRole('radio', { name: 'Welche Benutzer haben dieses Recht für das Ziel?' }))
    const usersQueryFields = Array.from(document.querySelectorAll('.query-input-group'))
    expect(usersQueryFields.map(field => field.querySelector('select')?.getAttribute('aria-label'))).toEqual([
      'Abgesichertes Objekt Treffer', 'Recht oder Rolle Treffer',
    ])
  })

  it.each(['empty', 'error'] as const)('shows the target authority %s state for a query', async authorityState => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Dokument 1' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) {
        if (authorityState === 'error') throw new Error('request failed')
        return response([])
      }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))
    fireEvent.change(await screen.findByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })

    if (authorityState === 'empty') {
      expect(await screen.findByText('Für diesen Objekttyp sind keine Rechte oder Rollen zur Abfrage freigegeben.')).toBeInTheDocument()
      expect(screen.queryByLabelText('Recht oder Rolle Treffer')).not.toBeInTheDocument()
    } else {
      expect(await screen.findByRole('alert')).toHaveTextContent('Die für diesen Objekttyp zulässigen Rechte und Rollen konnten nicht geladen werden.')
      expect(screen.queryByLabelText('Recht oder Rolle Treffer')).not.toBeInTheDocument()
    }
    expect(screen.getByRole('button', { name: 'Abfrage ausführen' })).toBeDisabled()
  })

  it('ignores a delayed authority response after choosing a different target type', async () => {
    let resolveDocumentAuthorities: ((value: Response) => void) | undefined
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/roles')) return response([{ id: 10, name: 'Prüfteam' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [
        { id: 1, typeId: 'demo.document', label: 'Dokument 1' },
        { id: 2, typeId: 'demo.system', label: 'System 2' },
      ] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return new Promise<Response>(resolve => { resolveDocumentAuthorities = resolve })
      if (path.endsWith('/secured-object-types/demo.system/authorities')) return response([{ authorityId: { type: 'ROLE', value: 10 } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))
    const targetSelect = await screen.findByLabelText('Abgesichertes Objekt Treffer')
    fireEvent.change(targetSelect, { target: { value: 'demo.document|1' } })
    expect(await screen.findByText('Zulässige Rechte und Rollen werden geladen …')).toBeInTheDocument()
    await waitFor(() => expect(resolveDocumentAuthorities).toBeDefined())
    fireEvent.change(targetSelect, { target: { value: 'demo.system|2' } })
    expect(await screen.findByRole('option', { name: 'Prüfteam (Rolle)' })).toBeInTheDocument()

    resolveDocumentAuthorities!(response([{ authorityId: { type: 'RIGHT', value: 9 } }]))
    await waitFor(() => expect(screen.queryByRole('option', { name: 'Dokument lesen (Recht)' })).not.toBeInTheDocument())
    expect(screen.getByRole('option', { name: 'Prüfteam (Rolle)' })).toBeInTheDocument()
  })

  it('ignores a delayed permission overview response after the selected subject changes', async () => {
    let resolveAlice: ((value: Response) => void) | undefined
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }, { id: 8, name: 'Bob Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Demo-Dokument 1' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      if (path.includes('/permissions?') && path.includes('subjectId=7')) return new Promise<Response>(resolve => { resolveAlice = resolve })
      if (path.includes('/permissions?') && path.includes('subjectId=8')) return response([{ id: 88, subjectId: { type: 'USER', value: 8 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: { id: 1, typeId: 'demo.document' } } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))
    const selection = await screen.findByLabelText('Benutzer oder Gruppe Treffer')
    fireEvent.change(selection, { target: { value: 'USER|7' } })
    await waitFor(() => expect(resolveAlice).toBeDefined())
    fireEvent.change(selection, { target: { value: 'USER|8' } })
    expect(await screen.findByText('Bob Demo · Dokument lesen · Demo-Dokument 1')).toBeInTheDocument()

    resolveAlice!(response([{ id: 77, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: 1, typeId: 'demo.document' } }]))
    await waitFor(() => expect(screen.queryByText('Alice Demo · Dokument lesen · Demo-Dokument 1')).not.toBeInTheDocument())
    expect(screen.getByText('Bob Demo · Dokument lesen · Demo-Dokument 1')).toBeInTheDocument()
  })

  it.each(['POST', 'follow-up GET'] as const)('keeps permission results and selection current with delayed %s', async delayPoint => {
    let resolvePost: ((value: Response) => void) | undefined
    let resolveAlice: ((value: Response) => void) | undefined
    let alicePermissionRequests = 0
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }, { id: 8, name: 'Bob Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }, { id: 10, name: 'Dokument schreiben' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Demo-Dokument 1' }, { id: 2, typeId: 'demo.document', label: 'Demo-Dokument 2' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }, { authorityId: { type: 'RIGHT', value: 10 } }])
      if (path.endsWith('/permissions') && init?.method === 'POST') {
        return delayPoint !== 'follow-up GET' ? new Promise<Response>(resolve => { resolvePost = resolve }) : response({ id: 22 }, 201)
      }
      if (path.includes('/permissions?') && path.includes('subjectId=7')) {
        alicePermissionRequests++
        if (alicePermissionRequests === 1) return response([])
        if (delayPoint === 'follow-up GET') return new Promise<Response>(resolve => { resolveAlice = resolve })
        return response([{ id: 77, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: 1, typeId: 'demo.document' } }])
      }
      if (path.includes('/permissions?') && path.includes('subjectId=8')) return response([{ id: 88, subjectId: { type: 'USER', value: 8 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: { id: 1, typeId: 'demo.document' } } }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Berechtigungen' }))
    fireEvent.change(await screen.findByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    await screen.findByText('Für diese Auswahl sind keine Berechtigungen vorhanden.')
    fireEvent.click(screen.getByRole('button', { name: 'Berechtigung erteilen' }))

    if (delayPoint !== 'follow-up GET') await waitFor(() => expect(resolvePost).toBeDefined())
    else await waitFor(() => expect(resolveAlice).toBeDefined())

    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|10' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|2' } })
    if (delayPoint !== 'follow-up GET') {
      fireEvent.change(screen.getByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|8' } })
      expect(await screen.findByText('Bob Demo · Dokument lesen · Demo-Dokument 1')).toBeInTheDocument()
    }

    if (delayPoint === 'POST') {
      resolvePost!(response({ id: 22 }, 201))
      await waitFor(() => expect(screen.queryByText('Alice Demo · Dokument lesen · Demo-Dokument 1')).not.toBeInTheDocument())
      expect(fetchMock.mock.calls.filter(call => String(call[0]).includes('/permissions?') && String(call[0]).includes('subjectId=7'))).toHaveLength(1)
      const grantCall = fetchMock.mock.calls.find(call => String(call[0]).endsWith('/permissions') && call[1]?.method === 'POST')!
      expect(JSON.parse((grantCall[1] as RequestInit).body as string)).toEqual({ subject: { type: 'USER', value: 7 }, authority: { type: 'RIGHT', value: 9 }, target: { typeId: 'demo.document', id: 1 } })
    } else if (delayPoint === 'follow-up GET') {
      resolveAlice!(response([{ id: 77, subjectId: { type: 'USER', value: 7 }, authorityId: { type: 'RIGHT', value: 9 }, target: { id: 1, typeId: 'demo.document' } }]))
      await waitFor(() => expect(screen.queryByText('Alice Demo · Dokument lesen · Demo-Dokument 1')).not.toBeInTheDocument())
    }
    if (delayPoint !== 'follow-up GET') {
      expect(screen.getByLabelText('Benutzer oder Gruppe Treffer')).toHaveValue('USER|8')
      expect(screen.getByText('Bob Demo · Dokument lesen · Demo-Dokument 1')).toBeInTheDocument()
    }
  })

  it.each([
    ['create', 'kind'], ['create', 'navigation'], ['edit', 'kind'], ['edit', 'navigation'],
  ] as const)('protects unsaved %s form data when changing %s', async (formMode, transition) => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 11, name: 'Alice Demo' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    await screen.findByRole('button', { name: 'Neu anlegen' })
    if (formMode === 'create') {
      fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
      fireEvent.change(screen.getByLabelText(/Benutzername/), { target: { value: 'Unsaved user' } })
    } else {
      fireEvent.click(await screen.findByRole('button', { name: 'Bearbeiten' }))
      fireEvent.change(screen.getByLabelText('Benutzername'), { target: { value: 'Unsaved edit' } })
    }

    if (transition === 'kind') fireEvent.click(getMasterdataTab('Gruppen'))
    else fireEvent.click(screen.getByRole('button', { name: 'Gruppenmitglieder' }))

    expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('Nicht gespeicherte Eingaben'))
    if (transition === 'kind') {
      expect(getMasterdataTab('Benutzer')).toHaveAttribute('aria-selected', 'true')
      expect(getMasterdataTab('Gruppen')).toHaveAttribute('aria-selected', 'false')
      expect(window.location.hash).not.toBe('#masterdata/groups')
      expect(screen.getByDisplayValue(formMode === 'create' ? 'Unsaved user' : 'Unsaved edit')).toBeInTheDocument()
    } else {
      expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
      expect(screen.getByDisplayValue(formMode === 'create' ? 'Unsaved user' : 'Unsaved edit')).toBeInTheDocument()
    }
  })

  it.each(['create', 'edit'] as const)('keeps direct Abbrechen behavior for an unsaved %s form', async formMode => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => String(input).endsWith('/auth/current')
      ? response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      : String(input).endsWith('/users/1') ? response({ id: 1 }) : String(input).endsWith('/users') ? response([{ id: 11, name: 'Alice Demo' }]) : response([]))
    vi.stubGlobal('fetch', fetchMock)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    await screen.findByRole('button', { name: 'Neu anlegen' })
    if (formMode === 'create') {
      fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
      fireEvent.change(screen.getByLabelText(/Benutzername/), { target: { value: 'Unsaved user' } })
    } else {
      fireEvent.click(await screen.findByRole('button', { name: 'Bearbeiten' }))
      fireEvent.change(screen.getByLabelText('Benutzername'), { target: { value: 'Unsaved edit' } })
    }
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
    expect(window.confirm).not.toHaveBeenCalled()
    expect(screen.queryByDisplayValue(/Unsaved/)).not.toBeInTheDocument()
  })

  it('switches record kinds immediately when the form has no entered values', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => String(input).endsWith('/auth/current')
      ? response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      : String(input).endsWith('/users/1') ? response({ id: 1 }) : response([]))
    vi.stubGlobal('fetch', fetchMock)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Neu anlegen' }))
    fireEvent.click(getMasterdataTab('Gruppen'))
    expect(window.confirm).not.toHaveBeenCalled()
    expect(getMasterdataTab('Gruppen')).toHaveAttribute('aria-selected', 'true')
    expect(window.location.hash).toBe('#masterdata/groups')
    expect(screen.queryByRole('heading', { name: 'Benutzer anlegen' })).not.toBeInTheDocument()
  })

  function stubMasterdataApi() {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 11, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [] }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/roles')) return response([{ id: 4, name: 'Prüfteam', containedRights: [] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    return fetchMock
  }

  it('presents Stammdaten object types as tabs without the former selection list, with Benutzer active by default', async () => {
    stubMasterdataApi()
    render(<App />)
    expect(await screen.findByText('Alice Demo')).toBeInTheDocument()
    expect(screen.queryByLabelText('Einträge verwalten')).not.toBeInTheDocument()
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
    expect(document.querySelector('select')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
    expect(screen.queryByText('Benutzer, Gruppen, Rechte und Rollen anlegen und pflegen.')).not.toBeInTheDocument()

    const tabList = screen.getByRole('tablist', { name: 'Objekttyp' })
    expect(tabList).toHaveClass('view-tabs')
    expect(screen.getAllByRole('tablist')).toHaveLength(1)
    const tabs = screen.getAllByRole('tab')
    expect(tabs.map(tab => tab.textContent)).toEqual(['Benutzer (1)', 'Gruppen (1)', 'Rechte (1)', 'Rollen (1)'])
    for (const [tab, name] of tabs.map((tab, index) => [tab, ['Benutzer', 'Gruppen', 'Rechte', 'Rollen'][index]] as const)) {
      expect(tab).toHaveAccessibleName(new RegExp(`^${name} \\(1\\)$`))
    }
    expect(tabs.map(tab => tab.getAttribute('aria-selected'))).toEqual(['true', 'false', 'false', 'false'])
    expect(tabs.map(tab => tab.getAttribute('tabindex'))).toEqual(['0', '-1', '-1', '-1'])
    const panel = screen.getByRole('tabpanel')
    expect(screen.getAllByRole('tabpanel')).toHaveLength(1)
    for (const tab of tabs) expect(tab).toHaveAttribute('aria-controls', panel.id)
    expect(panel).toHaveAttribute('aria-labelledby', tabs[0].id)
    expect(panel).toContainElement(screen.getByRole('button', { name: 'Neu anlegen' }))
    expect(panel).toContainElement(screen.getByText('Alice Demo'))
    expect(tabList.nextElementSibling).toBe(panel)
    expect(panel).toHaveAccessibleName('Benutzer (1)')
    expect(screen.queryByRole('heading', { name: 'Benutzer' })).not.toBeInTheDocument()
    expect(screen.queryByText('Benutzerkonto')).not.toBeInTheDocument()
    expect(screen.queryByText('Benutzer: Alice Demo')).not.toBeInTheDocument()
    expect(tabList.previousElementSibling).toBeNull()
    expect(tabList.closest('.task-panel')?.querySelector('.section-heading')).toBeNull()
    expect(screen.queryByText('1', { selector: '.record-count' })).not.toBeInTheDocument()
  })

  it('keeps only dynamic group and role counts as secondary descriptions in the list', async () => {
    stubMasterdataApi()
    render(<App />)
    await screen.findByText('Alice Demo')
    expect(screen.queryByText('Benutzerkonto')).not.toBeInTheDocument()
    expect(screen.queryByText('Zugriffsrecht')).not.toBeInTheDocument()

    fireEvent.click(getMasterdataTab('Gruppen'))
    expect(await screen.findByText('Redaktion')).toBeInTheDocument()
    expect(screen.getByText('0 Mitglieder')).toHaveClass('record-description')
    expect(screen.queryByText('Gruppe: Redaktion')).not.toBeInTheDocument()

    fireEvent.click(getMasterdataTab('Rollen'))
    expect(await screen.findByText('Prüfteam')).toBeInTheDocument()
    expect(screen.getByText('0 enthaltene Rechte oder Rollen')).toHaveClass('record-description')
    expect(screen.queryByText('Rolle: Prüfteam')).not.toBeInTheDocument()
  })

  it('omits unknown counts and shows zero only after a list successfully loads empty', async () => {
    let failUsers = true
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users') && failUsers) return response({ error: { code: 'INTERNAL_ERROR' } }, 500)
      if (path.endsWith('/users')) return response([])
      if (path.endsWith('/groups')) return response([])
      if (path.endsWith('/rights')) return response([])
      if (path.endsWith('/roles')) return response([])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    await screen.findByRole('alert')
    expect(screen.getAllByRole('tab').map(tab => tab.textContent)).toEqual([
      'Benutzer', 'Gruppen (0)', 'Rechte (0)', 'Rollen (0)',
    ])
    failUsers = false
    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }))
    await waitFor(() => expect(getMasterdataTab('Benutzer')).toHaveTextContent('Benutzer (0)'))
  })

  it('switches Stammdaten tabs with list and secondary count per object type', async () => {
    stubMasterdataApi()
    render(<App />)
    await screen.findByText('Alice Demo')
    fireEvent.click(getMasterdataTab('Rollen'))
    expect(await screen.findByText('Prüfteam')).toBeInTheDocument()
    expect(screen.queryByText('Alice Demo')).not.toBeInTheDocument()
    expect(getMasterdataTab('Rollen')).toHaveAttribute('aria-selected', 'true')
    expect(getMasterdataTab('Benutzer')).toHaveAttribute('aria-selected', 'false')
    expect(screen.getByRole('tabpanel')).toHaveAttribute('aria-labelledby', getMasterdataTab('Rollen').id)
    expect(screen.queryByRole('heading', { name: 'Rollen' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    expect(screen.getByRole('heading', { name: 'Rolle anlegen' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Rolle anlegen' })).toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/Datensatz|Datensätze|Beziehung/)
  })

  it('moves between Stammdaten tabs with arrow keys, Home, and End and selects the focused tab', async () => {
    stubMasterdataApi()
    render(<App />)
    await screen.findByText('Alice Demo')
    const tab = getMasterdataTab
    tab('Benutzer').focus()
    fireEvent.keyDown(tab('Benutzer'), { key: 'ArrowRight' })
    expect(tab('Gruppen')).toHaveAttribute('aria-selected', 'true')
    expect(document.activeElement).toBe(tab('Gruppen'))
    expect(tab('Gruppen')).toHaveAttribute('tabindex', '0')
    expect(tab('Benutzer')).toHaveAttribute('tabindex', '-1')
    expect(await screen.findByText('Redaktion')).toBeInTheDocument()
    fireEvent.keyDown(tab('Gruppen'), { key: 'End' })
    expect(tab('Rollen')).toHaveAttribute('aria-selected', 'true')
    expect(document.activeElement).toBe(tab('Rollen'))
    fireEvent.keyDown(tab('Rollen'), { key: 'ArrowRight' })
    expect(tab('Rollen')).toHaveAttribute('aria-selected', 'true')
    fireEvent.keyDown(tab('Rollen'), { key: 'ArrowLeft' })
    expect(tab('Rechte')).toHaveAttribute('aria-selected', 'true')
    expect(document.activeElement).toBe(tab('Rechte'))
    fireEvent.keyDown(tab('Rechte'), { key: 'Home' })
    expect(tab('Benutzer')).toHaveAttribute('aria-selected', 'true')
    expect(document.activeElement).toBe(tab('Benutzer'))
    fireEvent.keyDown(tab('Benutzer'), { key: 'ArrowLeft' })
    expect(tab('Benutzer')).toHaveAttribute('aria-selected', 'true')
    expect(window.location.hash).toBe('#masterdata/users')
  })

  it('keeps the Stammdaten tab and unsaved input when the discard warning is declined on a keyboard tab change', async () => {
    stubMasterdataApi()
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Neu anlegen' }))
    fireEvent.change(screen.getByLabelText(/Benutzername/), { target: { value: 'Unsaved user' } })
    const usersTab = getMasterdataTab('Benutzer')
    usersTab.focus()
    fireEvent.keyDown(usersTab, { key: 'ArrowRight' })
    expect(confirm).toHaveBeenCalledWith('Nicht gespeicherte Eingaben im Formular für Benutzer gehen verloren, wenn Sie zu Gruppen wechseln. Möchten Sie fortfahren?')
    expect(usersTab).toHaveAttribute('aria-selected', 'true')
    expect(document.activeElement).toBe(usersTab)
    expect(screen.getByDisplayValue('Unsaved user')).toBeInTheDocument()
    expect(window.location.hash).not.toBe('#masterdata/groups')

    confirm.mockReturnValue(true)
    fireEvent.click(getMasterdataTab('Gruppen'))
    expect(getMasterdataTab('Gruppen')).toHaveAttribute('aria-selected', 'true')
    expect(screen.queryByDisplayValue('Unsaved user')).not.toBeInTheDocument()
    expect(window.location.hash).toBe('#masterdata/groups')
  })

  it.each([['#masterdata', 'Benutzer'], ['#masterdata/users', 'Benutzer'], ['#masterdata/groups', 'Gruppen'], ['#masterdata/rights', 'Rechte'], ['#masterdata/roles', 'Rollen']])('opens the address %s with the %s tab active', async (hash, tabName) => {
    window.history.replaceState(null, '', `/${hash}`)
    stubMasterdataApi()
    render(<App />)
    expect(await screen.findByRole('tab', { name: new RegExp(`^${tabName}(?: \\(\\d+\\))?$`) })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getAllByRole('tab').filter(tab => tab.getAttribute('aria-selected') === 'true')).toHaveLength(1)
    expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
    expect(window.location.hash).toBe(hash)
  })

  it('writes one address per Stammdaten tab and restores section and tab on Back and Forward', async () => {
    stubMasterdataApi()
    render(<App />)
    await screen.findByText('Alice Demo')
    fireEvent.click(getMasterdataTab('Rechte'))
    expect(window.location.hash).toBe('#masterdata/rights')
    fireEvent.click(getMasterdataTab('Rollen'))
    expect(window.location.hash).toBe('#masterdata/roles')
    fireEvent.click(screen.getByRole('button', { name: 'Rolleninhalte' }))
    expect(window.location.hash).toBe('#role-contents')

    window.history.back()
    await waitFor(() => expect(getMasterdataTab('Rollen')).toHaveAttribute('aria-selected', 'true'))
    expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument()
    window.history.back()
    await waitFor(() => expect(getMasterdataTab('Rechte')).toHaveAttribute('aria-selected', 'true'))
    expect(await screen.findByText('Dokument lesen')).toBeInTheDocument()
    window.history.forward()
    await waitFor(() => expect(getMasterdataTab('Rollen')).toHaveAttribute('aria-selected', 'true'))
  })

  it('protects unsaved input with the same warning when browser Back would change the Stammdaten tab', async () => {
    stubMasterdataApi()
    render(<App />)
    await screen.findByText('Alice Demo')
    fireEvent.click(getMasterdataTab('Gruppen'))
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    fireEvent.change(screen.getByLabelText(/^Name/), { target: { value: 'Unsaved group' } })
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    window.history.back()
    await waitFor(() => expect(confirm).toHaveBeenCalledWith(expect.stringContaining('Nicht gespeicherte Eingaben im Formular für Gruppe gehen verloren, wenn Sie zu Benutzer wechseln.')))
    expect(getMasterdataTab('Gruppen')).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByDisplayValue('Unsaved group')).toBeInTheDocument()
    await waitFor(() => expect(window.location.hash).toBe('#masterdata/groups'))

    confirm.mockReturnValue(true)
    window.history.back()
    await waitFor(() => expect(getMasterdataTab('Benutzer')).toHaveAttribute('aria-selected', 'true'))
    expect(screen.queryByDisplayValue('Unsaved group')).not.toBeInTheDocument()
  })

  it('uses master-detail group selection, readable member labels, inferred add type, and inverse undo', async () => {
    let members: { type: string; value: number }[] = [{ type: 'USER', value: 5 }]
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: { value: 5 }, name: 'Alice Demo' }, { id: 6, name: 'Bob Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members }, { id: 7, name: 'Support', members: [] }])
      if (path.endsWith('/roles')) return response([])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [] })
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'DELETE') { members = []; return response(undefined, 204) }
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'PUT') { members = [{ type: 'USER', value: 5 }]; return response(undefined, 204) }
      if (path.endsWith('/groups/3/members/USER/6') && init?.method === 'PUT') { members = [...members, { type: 'USER', value: 6 }]; return response(undefined, 204) }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    expect(await screen.findByRole('heading', { name: 'Gruppenmitglieder' })).toBeInTheDocument()
    expect(window.location.hash).toBe('#group-members')
    expect(screen.queryByRole('tablist')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Redaktion' })).toBeInTheDocument()
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    expect(await screen.findByRole('heading', { name: 'Redaktion' })).toBeInTheDocument()
    expect(screen.getByText('Alice Demo (Benutzer)')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Zuordnung zu „Alice Demo“ aus Gruppe „Redaktion“ entfernen' })).toBeInTheDocument()
    expect(screen.queryByText(/\b(3|5)\b/)).not.toBeInTheDocument()

    fireEvent.change(screen.getByRole('combobox', { name: 'Mitglied hinzufügen' }), { target: { value: 'Bob' } })
    fireEvent.click(screen.getByRole('option', { name: 'Bob Demo (Benutzer)' }))
    let expireHighlight: (() => void) | undefined
    const originalSetTimeout = window.setTimeout.bind(window)
    vi.spyOn(window, 'setTimeout').mockImplementation((handler, timeout, ...args) => {
      if (timeout === 5000) {
        expireHighlight = handler as () => void
        return 0
      }
      return originalSetTimeout(handler, timeout, ...args)
    })
    fireEvent.click(screen.getByRole('button', { name: 'Hinzufügen' }))
    expect(await screen.findByText('Zuordnung wurde hinzugefügt.')).toBeInTheDocument()
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/groups/3/members/USER/6') && call[1]?.method === 'PUT')).toBe(true)

    const memberList = screen.getByRole('heading', { name: 'Mitglieder' }).parentElement?.querySelector('ul')
    expect(memberList?.firstElementChild).toHaveTextContent('Bob Demo (Benutzer)')
    expect(memberList?.firstElementChild).toHaveTextContent('Neu hinzugefügt')
    expect(memberList?.lastElementChild).toHaveTextContent('Alice Demo (Benutzer)')
    expect(document.querySelector('.relationship-announcement')).toHaveTextContent('Zuordnung wurde hinzugefügt.')

    expect(expireHighlight).toBeDefined()
    act(() => expireHighlight?.())
    expect(memberList?.firstElementChild).toHaveTextContent('Bob Demo (Benutzer)')
    expect(memberList?.firstElementChild).not.toHaveTextContent('Neu hinzugefügt')
    expect(memberList?.lastElementChild).toHaveTextContent('Alice Demo (Benutzer)')

    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung zu „Alice Demo“ aus Gruppe „Redaktion“ entfernen' }))
    expect(await screen.findByRole('button', { name: 'Rückgängig' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Mitglieder' }).parentElement?.querySelector('ul')?.firstElementChild).toHaveTextContent('Alice Demo wurde aus „Redaktion“ entfernt.')
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/groups/3/members/USER/5') && call[1]?.method === 'DELETE')).toBe(true)
    fireEvent.click(screen.getByRole('button', { name: 'Rückgängig' }))
    await waitFor(() => expect(fetchMock.mock.calls.filter(call => String(call[0]).endsWith('/groups/3/members/USER/5') && call[1]?.method === 'PUT')).toHaveLength(1))
  })

  it('keeps relationship candidate suggestions separate from the stable add-button row without a view switch inside the task', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 5, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))

    expect(screen.queryByRole('tablist')).not.toBeInTheDocument()
    expect(screen.queryByRole('tab')).not.toBeInTheDocument()
    expect(screen.queryByRole('tabpanel')).not.toBeInTheDocument()

    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    const addButton = screen.getByRole('button', { name: 'Hinzufügen' })
    const entryRow = addButton.parentElement
    expect(entryRow).toHaveClass('relationship-entry-row')
    expect(entryRow?.querySelector('input')).toBeInTheDocument()
    expect(entryRow?.querySelector('ul[role="listbox"]')).not.toBeInTheDocument()
    fireEvent.change(screen.getByRole('combobox', { name: 'Mitglied hinzufügen' }), { target: { value: 'Alice' } })
    expect(screen.getByRole('option', { name: 'Alice Demo (Benutzer)' })).toBeInTheDocument()
    expect(addButton.parentElement).toBe(entryRow)
    expect(entryRow?.querySelector('.relationship-search ul[role="listbox"]')).toHaveClass('relationship-candidates')
    expect(screen.getByRole('listbox')).toBeInTheDocument()
    fireEvent.keyDown(screen.getByRole('combobox', { name: 'Mitglied hinzufügen' }), { key: 'ArrowDown' })
    fireEvent.keyDown(screen.getByRole('combobox', { name: 'Mitglied hinzufügen' }), { key: 'Enter' })
    expect(screen.getByRole('option', { name: 'Alice Demo (Benutzer)' })).toHaveAttribute('aria-selected', 'true')
    expect(addButton.parentElement).toBe(entryRow)
  })

  it('reports failed undo, reloads relationship server truth, and does not announce a successful restore', async () => {
    let members: { type: string; value: number }[] = [{ type: 'USER', value: 5 }]
    let failUndo = true
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 5, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members }])
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'DELETE') { members = []; return response(undefined, 204) }
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'PUT' && failUndo) return response({ error: { code: 'CONFLICT' } }, 409)
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung zu „Alice Demo“ aus Gruppe „Redaktion“ entfernen' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Die Bibliothek hat die Änderung abgelehnt.')
    expect(await screen.findByText('Die Zuordnung zu Alice Demo konnte nicht wiederhergestellt werden. Die aktuellen Daten werden neu geladen.')).toBeInTheDocument()
    expect(screen.queryByText('Zuordnung zu Alice Demo wurde wiederhergestellt.')).not.toBeInTheDocument()
    await waitFor(() => expect(fetchMock.mock.calls.filter(call => String(call[0]).endsWith('/groups') && (!call[1] || call[1].method === 'GET')).length).toBeGreaterThanOrEqual(3))
    expect(screen.getByRole('button', { name: 'Redaktion' })).toBeInTheDocument()
    expect(screen.getByText('Für diese Gruppe sind noch keine Mitglieder zugeordnet.')).toBeInTheDocument()
    expect(fetchMock.mock.calls.filter(call => String(call[0]).endsWith('/secured-objects/catalog'))).toHaveLength(0)
  })

  it('filters duplicate and self group options and does not carry group state into Rolleninhalte', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [{ type: 'GROUP', value: 7 }] }, { id: 7, name: 'Support', members: [] }])
      if (path.endsWith('/roles')) return response([{ id: 4, name: 'Prüfteam', containedRights: [] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    fireEvent.change(screen.getByRole('combobox', { name: 'Mitglied hinzufügen' }), { target: { value: 'Support' } })
    expect(screen.queryByRole('option', { name: 'Support (Gruppe)' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByRole('combobox', { name: 'Mitglied hinzufügen' }), { target: { value: 'Redaktion' } })
    expect(screen.queryByRole('option', { name: 'Redaktion (Gruppe)' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Rolleninhalte' }))
    expect(await screen.findByRole('heading', { name: 'Rolleninhalte' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Rolleninhalte' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('button', { name: 'Prüfteam' })).toBeInTheDocument()
    expect(screen.getByText('Wählen Sie eine Rolle, um ihre direkten Zuordnungen anzusehen.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Redaktion' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Prüfteam' })).not.toBeInTheDocument()
  })

  it('keeps master and detail visible together and does not show a back-to-list action', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    const masterEntry = await screen.findByRole('button', { name: 'Redaktion' })
    fireEvent.click(masterEntry)
    expect(screen.getByRole('heading', { name: 'Redaktion' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Redaktion' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Zurück zu (Gruppen|Rollen)/ })).not.toBeInTheDocument()
  })

  it('does not carry selection, search terms, undo, highlight, or announcements between Gruppenmitglieder and Rolleninhalte', async () => {
    let members: { type: string; value: number }[] = [{ type: 'USER', value: 5 }]
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 5, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members }])
      if (path.endsWith('/roles')) return response([{ id: 4, name: 'Prüfteam', containedRights: [] }])
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'DELETE') { members = []; return response(undefined, 204) }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    fireEvent.change(await screen.findByLabelText('Gruppen durchsuchen'), { target: { value: 'Red' } })
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung zu „Alice Demo“ aus Gruppe „Redaktion“ entfernen' }))
    expect(await screen.findByRole('button', { name: 'Rückgängig' })).toBeInTheDocument()
    expect(document.querySelector('.relationship-announcement')).toHaveTextContent('Zuordnung zu Alice Demo wurde entfernt.')

    fireEvent.click(screen.getByRole('button', { name: 'Rolleninhalte' }))
    expect(await screen.findByText('Wählen Sie eine Rolle, um ihre direkten Zuordnungen anzusehen.')).toBeInTheDocument()
    expect(screen.getByLabelText('Rollen durchsuchen')).toHaveValue('')
    expect(screen.getByRole('button', { name: 'Prüfteam' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Redaktion' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument()
    expect(document.querySelector('.relationship-announcement')).toBeEmptyDOMElement()

    fireEvent.click(screen.getByRole('button', { name: 'Gruppenmitglieder' }))
    expect(await screen.findByText('Wählen Sie eine Gruppe, um ihre direkten Zuordnungen anzusehen.')).toBeInTheDocument()
    expect(screen.getByLabelText('Gruppen durchsuchen')).toHaveValue('')
    expect(screen.getByRole('button', { name: 'Redaktion' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument()
    expect(document.querySelector('.relationship-announcement')).toBeEmptyDOMElement()
  })

  it('opens Gruppenmitglieder and Rolleninhalte as separate navigation places without a tab bar or mechanism terms', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [] }])
      if (path.endsWith('/roles')) return response([{ id: 4, name: 'Prüfteam', containedRights: [] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    const navigation = await screen.findByRole('navigation', { name: 'Verwaltungsaufgaben' })
    expect(Array.from(navigation.querySelectorAll('button')).map(button => button.textContent)).toEqual(['Stammdaten', 'Gruppenmitglieder', 'Rolleninhalte', 'Berechtigungen', 'Zugriffe prüfen', 'Demo-Objekte'])
    expect(screen.getByRole('navigation', { name: 'Administration' })).toHaveTextContent('Administration')
    expect(screen.queryByRole('button', { name: 'Beziehungen' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Datensätze' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Gruppenmitglieder' }))
    expect(await screen.findByRole('heading', { name: 'Gruppenmitglieder' })).toBeInTheDocument()
    expect(screen.getByText('Mitglieder von Gruppen ansehen und verwalten.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Gruppenmitglieder verwalten' })).toBeInTheDocument()
    expect(screen.queryByRole('tablist')).not.toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Redaktion' })).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Rolleninhalte' }))
    expect(await screen.findByRole('heading', { name: 'Rolleninhalte' })).toBeInTheDocument()
    expect(screen.getByText('Rechte und Rollen innerhalb von Rollen ansehen und verwalten.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Rolleninhalte verwalten' })).toBeInTheDocument()
    expect(screen.queryByRole('tablist')).not.toBeInTheDocument()
    expect(window.location.hash).toBe('#role-contents')
    expect(document.body.textContent).not.toMatch(/Datensatz|Datensätze|Beziehung/)
  })

  it.each([['#group-members', 'Gruppenmitglieder'], ['#role-contents', 'Rolleninhalte'], ['#relationships', 'Gruppenmitglieder'], ['#records', 'Stammdaten']])('opens the address %s directly in %s', async (hash, heading) => {
    window.history.replaceState(null, '', `/${hash}`)
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    expect(await screen.findByRole('heading', { name: heading })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: heading })).toHaveAttribute('aria-current', 'page')
    if (hash === '#relationships') await waitFor(() => expect(window.location.hash).toBe('#group-members'))
    if (hash === '#records') {
      expect(getMasterdataTab('Benutzer')).toHaveAttribute('aria-selected', 'true')
      await waitFor(() => expect(window.location.hash).toBe('#masterdata/users'))
    }
  })

  it('supports a direct Administration hash route and protects dirty forms when navigating there', async () => {
    window.history.replaceState(null, '', '/#administration')
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    expect(await screen.findByRole('heading', { name: 'Administration' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Zustand zurücksetzen' })).toBeInTheDocument()
    expect(screen.queryByRole('contentinfo')).not.toBeInTheDocument()
    expect(screen.getByText(/Nur lokal · Änderungen gelten bis zum Beenden; dann gehen alle Änderungen verloren\./)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Stammdaten' }))
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    fireEvent.change(screen.getByLabelText(/Benutzername/), { target: { value: 'Unsaved user' } })
    fireEvent.click(screen.getByRole('button', { name: 'Administration' }))
    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('Administration'))
    expect(screen.getByDisplayValue('Unsaved user')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Benutzer anlegen' })).toBeInTheDocument()
  })

  it('filters detectable role cycles before offering nested roles', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/roles')) return response([
        { id: 4, name: 'Elternrolle', containedRights: [{ type: 'ROLE', value: 6 }] },
        { id: 6, name: 'Kindrolle', containedRights: [] },
      ])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Rolleninhalte' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Kindrolle' }))
    fireEvent.change(screen.getByRole('combobox', { name: 'Recht oder Rolle hinzufügen' }), { target: { value: 'Elternrolle' } })
    expect(screen.queryByRole('option', { name: 'Elternrolle (Rolle)' })).not.toBeInTheDocument()
  })

  it('searches rights and roles together, routes each selected type and omits technical identifiers', async () => {
    let roles = [{ id: 4, name: 'Elternteam', containedRights: [] as { type: string; value: number }[] }, { id: 5, name: 'Prüfteam', containedRights: [] as { type: string; value: number }[] }, { id: 6, name: 'Unterteam', containedRights: [] as { type: string; value: number }[] }]
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/roles')) return response(roles)
      if (path.endsWith('/roles/4/authorities/RIGHT/9') && init?.method === 'PUT') { roles = roles.map(role => role.id === 4 ? { ...role, containedRights: [...role.containedRights, { type: 'RIGHT', value: 9 }] } : role); return response(undefined, 204) }
      if (path.endsWith('/roles/4/authorities/ROLE/6') && init?.method === 'PUT') { roles = roles.map(role => role.id === 4 ? { ...role, containedRights: [...role.containedRights, { type: 'ROLE', value: 6 }] } : role); return response(undefined, 204) }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    const { container } = render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Rolleninhalte' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Elternteam' }))
    const search = screen.getByRole('combobox', { name: 'Recht oder Rolle hinzufügen' })
    expect(screen.queryByRole('group', { name: 'Art des Eintrags' })).not.toBeInTheDocument()
    fireEvent.change(search, { target: { value: 'Unterteam' } })
    expect(screen.getByRole('option', { name: 'Unterteam (Rolle)' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('option', { name: 'Unterteam (Rolle)' }))
    fireEvent.click(screen.getByRole('button', { name: 'Hinzufügen' }))
    await waitFor(() => expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/roles/4/authorities/ROLE/6') && call[1]?.method === 'PUT')).toBe(true))
    expect(await screen.findByText('Unterteam (Rolle)')).toBeInTheDocument()
    fireEvent.change(screen.getByRole('combobox', { name: 'Recht oder Rolle hinzufügen' }), { target: { value: 'Prüfteam' } })
    expect(screen.getByRole('option', { name: 'Prüfteam (Rolle)' })).toBeInTheDocument()
    fireEvent.change(screen.getByRole('combobox', { name: 'Recht oder Rolle hinzufügen' }), { target: { value: 'Dokument' } })
    expect(screen.getByRole('option', { name: 'Dokument lesen (Recht)' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('option', { name: 'Dokument lesen (Recht)' }))
    fireEvent.click(screen.getByRole('button', { name: 'Hinzufügen' }))
    await waitFor(() => expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/roles/4/authorities/RIGHT/9') && call[1]?.method === 'PUT')).toBe(true))
    expect(container).not.toHaveTextContent(/\b(4|6|9)\b/)
  })

  it('gives each row-removal action a distinct, subject-specific accessible name', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 5, name: 'Alice Demo' }, { id: 6, name: 'Bob Demo' }])
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [{ type: 'USER', value: 5 }, { type: 'USER', value: 6 }] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    expect(screen.getByRole('button', { name: 'Zuordnung zu „Alice Demo“ aus Gruppe „Redaktion“ entfernen' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Zuordnung zu „Bob Demo“ aus Gruppe „Redaktion“ entfernen' })).toBeInTheDocument()
  })

  it('separates direct rights and roles, drills into nested roles, and protects known system roles', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, _init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/roles')) return response([
        { id: 4, name: 'Prüfteam', containedRights: [{ type: 'RIGHT', value: 9 }, { type: 'ROLE', value: 6 }] },
        { id: 6, name: 'Unterteam', containedRights: [] },
        { id: 8, name: 'Security Administrator', containedRights: [{ type: 'RIGHT', value: 9 }] },
      ])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Rolleninhalte' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Prüfteam' }))
    expect(await screen.findByRole('heading', { name: 'Direkte Rechte' })).toBeInTheDocument()
    expect(screen.getByText('Dokument lesen (Recht)')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Enthaltene Rollen' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Rolle „Unterteam“ öffnen' }))
    expect(await screen.findByRole('heading', { name: 'Unterteam' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Zurück zur vorherigen Rolle' }))
    expect(await screen.findByRole('heading', { name: 'Prüfteam' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Security Administrator' }))
    expect(await screen.findAllByText('Geschützte Systemrolle')).toHaveLength(2)
    expect(screen.getByText('Diese Systemrolle ist geschützt. Ihr Inhalt kann hier nicht geändert werden.')).toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: 'Recht oder Rolle hinzufügen' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /entfernen/i })).not.toBeInTheDocument()
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT' || init?.method === 'DELETE')).toBe(false)
  })

  it('registers catalog selections and confirms unregister without rendering a registration status', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Demo-Dokument 1' }] })
      if (path.endsWith('/secured-objects') && init?.method === 'POST') return response(undefined, 204)
      return response(undefined, 204)
    })
    vi.stubGlobal('fetch', fetchMock)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Demo-Objekte' }))
    const objectSelect = await screen.findByLabelText('Demo-Objekt')
    expect(screen.getByRole('option', { name: 'Demo-Dokument 1 (Dokument)' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /demo\.document|SystemObject/ })).not.toBeInTheDocument()
    fireEvent.change(objectSelect, { target: { value: '1' } })
    expect(screen.queryByText(/registriert|nicht registriert/i)).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Objekt registrieren' }))
    await screen.findByText('Objektregistrierung wurde ausgeführt.')
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/secured-objects') && call[1]?.method === 'POST')).toBe(true)
    fireEvent.click(screen.getByRole('button', { name: 'Abmeldeversuch starten' }))
    expect(window.confirm).toHaveBeenCalled()
    expect(fetchMock.mock.calls.some(call => String(call[0]).includes('/secured-objects/demo.document/1') && call[1]?.method === 'DELETE')).toBe(false)
  })

  it('ignores a delayed record response after switching to another record kind', async () => {
    let resolveUsers: ((value: Response) => void) | undefined
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return new Promise<Response>(resolve => { resolveUsers = resolve })
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion' }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    await waitFor(() => expect(resolveUsers).toBeDefined())
    fireEvent.click(getMasterdataTab('Gruppen'))
    expect(await screen.findByText('Redaktion')).toBeInTheDocument()

    resolveUsers!(response([{ id: 11, name: 'Veralteter Benutzer' }]))
    await waitFor(() => expect(screen.queryByText('Veralteter Benutzer')).not.toBeInTheDocument())
    expect(screen.getByText('Redaktion')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Löschen' })).toBeInTheDocument()
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/users/11'))).toBe(false)
  })

  it('ignores a delayed record response after leaving the record task', async () => {
    let resolveUsers: ((value: Response) => void) | undefined
    let userListRequests = 0
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) {
        userListRequests++
        return userListRequests === 1 ? new Promise<Response>(resolve => { resolveUsers = resolve }) : response([])
      }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    await waitFor(() => expect(resolveUsers).toBeDefined())
    fireEvent.click(screen.getByRole('button', { name: 'Gruppenmitglieder' }))
    await screen.findByRole('heading', { name: 'Gruppenmitglieder' })
    resolveUsers!(response([{ id: 11, name: 'Veralteter Benutzer' }]))
    await waitFor(() => expect(screen.queryByText('Veralteter Benutzer')).not.toBeInTheDocument())
    expect(screen.queryByText('Veralteter Benutzer')).not.toBeInTheDocument()
  })

  it('clears a query answer when an input changes while the request is pending', async () => {
    let resolveCheck: ((value: Response) => void) | undefined
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Demo-Dokument 1' }, { id: 2, typeId: 'demo.document', label: 'Demo-Dokument 2' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      if (path.includes('/permissions/check?')) return new Promise<Response>(resolve => { resolveCheck = resolve })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))
    fireEvent.change(await screen.findByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    fireEvent.click(screen.getByRole('button', { name: 'Abfrage ausführen' }))
    await waitFor(() => expect(resolveCheck).toBeDefined())

    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|2' } })
    resolveCheck!(response({ allowed: true }))

    await waitFor(() => expect(screen.queryByText('Zugriff erlaubt', { selector: '.query-result-announcement' })).not.toBeInTheDocument())
    expect(document.querySelector('.query-check-lamp')).not.toHaveClass('allowed', 'denied')
    expect(document.querySelector('.query-announcement')).toBeEmptyDOMElement()
    expect(screen.queryByText('Abfrageergebnis')).not.toBeInTheDocument()
  })

  it('clears an existing query answer when any selected value changes', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: 7, name: 'Alice Demo' }])
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [{ id: 1, typeId: 'demo.document', label: 'Demo-Dokument 1' }, { id: 2, typeId: 'demo.document', label: 'Demo-Dokument 2' }] })
      if (path.endsWith('/secured-object-types/demo.document/authorities')) return response([{ authorityId: { type: 'RIGHT', value: 9 } }])
      if (path.includes('/permissions/check?')) return response({ allowed: true })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Zugriffe prüfen' }))
    fireEvent.change(await screen.findByLabelText('Benutzer oder Gruppe Treffer'), { target: { value: 'USER|7' } })
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|1' } })
    await screen.findByRole('option', { name: 'Dokument lesen (Recht)' })
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'RIGHT|9' } })
    fireEvent.click(screen.getByRole('button', { name: 'Abfrage ausführen' }))
    expect(await screen.findByText('Zugriff erlaubt', { selector: '.query-result-announcement' })).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|2' } })
    expect(screen.queryByText('Zugriff erlaubt', { selector: '.query-result-announcement' })).not.toBeInTheDocument()
    expect(document.querySelector('.query-check-lamp')).not.toHaveClass('allowed', 'denied')
    expect(document.querySelector('.query-announcement')).toBeEmptyDOMElement()
  })

  it('explains and prevents removal of an unresolved relationship', async () => {
    const requestMethods: (string | undefined)[] = []
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      requestMethods.push(init?.method)
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups')) return response([{ id: 3, name: 'Redaktion', members: [{ type: 'USER', value: 55 }] }])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))

    expect(await screen.findByText('Zuordnung kann nicht zugeordnet werden')).toBeInTheDocument()
    expect(screen.getByText('Die zugehörigen Daten fehlen. Laden Sie die Referenzen neu; bis dahin ist das Entfernen gesperrt.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Zuordnung zu „Nicht auflösbare Referenz“ aus Gruppe „Redaktion“ entfernen' })).toBeDisabled()
    expect(requestMethods).not.toContain('DELETE')
  })

  it('shows relationship loading, empty, and retryable error states without selecting the first entity', async () => {
    let fail = true
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups') && fail) return response({ error: { code: 'INTERNAL_ERROR' } }, 500)
      if (path.endsWith('/groups')) return response([])
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Gruppen, Mitglieder und Referenzen konnten nicht geladen werden.')
    fail = false
    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }))
    expect(await screen.findByText('Noch keine Gruppen vorhanden. Legen Sie zuerst einen Eintrag im Bereich Stammdaten an.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Redaktion' })).not.toBeInTheDocument()
  })

  it('filters duplicate role rights and leaves a persistent undo available until another action', async () => {
    let containedRights: { type: string; value: number }[] = [{ type: 'RIGHT', value: 9 }]
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/rights')) return response([{ id: 9, name: 'Dokument lesen' }, { id: 10, name: 'Dokument ändern' }])
      if (path.endsWith('/roles')) return response([{ id: 4, name: 'Prüfteam', containedRights }])
      if (path.endsWith('/roles/4/authorities/RIGHT/9') && init?.method === 'DELETE') { containedRights = []; return response(undefined, 204) }
      if (path.endsWith('/roles/4/authorities/RIGHT/9') && init?.method === 'PUT') { containedRights = [{ type: 'RIGHT', value: 9 }]; return response(undefined, 204) }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Rolleninhalte' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Prüfteam' }))
    expect(screen.getByText('Dokument lesen (Recht)')).toBeInTheDocument()
    fireEvent.change(screen.getByRole('combobox', { name: 'Recht oder Rolle hinzufügen' }), { target: { value: 'Dokument lesen' } })
    expect(screen.queryByRole('option', { name: 'Dokument lesen (Recht)' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung zu „Dokument lesen“ aus Rolle „Prüfteam“ entfernen' }))
    expect(await screen.findByRole('button', { name: 'Rückgängig' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Schließen' })).toBeInTheDocument()
    await new Promise(resolve => setTimeout(resolve, 50))
    expect(screen.getByRole('button', { name: 'Rückgängig' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Schließen' }))
    expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument()
  })

  it('announces the requested relationship data while loading without showing stale details', async () => {
    let resolveGroups: ((value: Response) => void) | undefined
    let groupRequest = 0
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/groups')) {
        groupRequest++
        return groupRequest <= 2 ? response([{ id: 3, name: 'Redaktion', members: [] }]) : new Promise<Response>(resolve => { resolveGroups = resolve })
      }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Gruppenmitglieder' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Redaktion' }))
    fireEvent.click(screen.getByRole('button', { name: 'Daten aktualisieren' }))
    expect(await screen.findByText('Gruppen werden geladen …')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Redaktion' })).not.toBeInTheDocument()
    resolveGroups?.(response([{ id: 3, name: 'Redaktion', members: [] }]))
    expect(await screen.findByRole('heading', { name: 'Redaktion' })).toBeInTheDocument()
  })

  it('keeps focus inside a busy confirmation dialog', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/admin/reset')) return response({ operationId: 'reset-operation' }, 202)
      if (path.endsWith('/admin/reset/reset-operation')) return response({ status: 'COMPLETED' })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Stammdaten' }))
    fireEvent.click(screen.getByRole('navigation', { name: 'Administration' }).querySelector('button')!)
    fireEvent.click(await screen.findByRole('button', { name: 'Zustand zurücksetzen' }))
    fireEvent.click(screen.getByRole('button', { name: 'Bestätigen und zurücksetzen' }))
    const dialog = screen.getByRole('dialog')
    await waitFor(() => expect(dialog).toHaveAttribute('aria-busy', 'true'))
    expect(document.activeElement).toBe(dialog)
    fireEvent.keyDown(document, { key: 'Tab' })
    expect(document.activeElement).toBe(dialog)
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument(), { timeout: 2000 })
  })

  it('navigates to the audit history with its own hash and restores navigation on Back', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/audit-events')) return response({ items: [], nextCursor: null })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByRole('heading', { name: 'Stammdaten' })

    const historyNav = screen.getByRole('navigation', { name: 'System' })
    fireEvent.click(within(historyNav).getByRole('button', { name: 'Änderungshistorie' }))
    expect(await screen.findByRole('heading', { name: 'Änderungshistorie' })).toBeInTheDocument()
    expect(window.location.hash).toBe('#history')
    expect(screen.getByText(/protokollierte Aktivitäten der aktuellen Laufzeit/)).toBeInTheDocument()
    expect(screen.getByText(/keine Vorher-\/Nachher-Diffs/)).toBeInTheDocument()
    expect(screen.getByText(/keine Vollständigkeit zugesagt/)).toBeInTheDocument()
    expect(fetchMock.mock.calls.some(call => String(call[0]) === '/api/v1/audit-events')).toBe(true)
    expect(fetchMock.mock.calls.some(call => String(call[0]).includes('offset') || String(call[0]).includes('limit'))).toBe(false)

    window.history.back()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Stammdaten' })).toBeInTheDocument())
    await waitFor(() => expect(window.location.hash).not.toBe('#history'))
  })

  it('loads twenty audit events per cursor page, appends in server order, and announces results without moving focus', async () => {
    const firstPage = Array.from({ length: 20 }, (_, index) => ({
      timestamp: Date.UTC(2026, 0, 1, 0, 0, 20 - index), principal: index === 0 ? null : `Person ${index}`,
      action: `Aktion ${index}`, target: `Ziel ${index}`, outcome: 'Erfolgreich',
    }))
    const secondPage = [{ timestamp: Date.UTC(2026, 0, 1), principal: 'Person neu', action: 'Letzte Aktion', target: 'Letztes Ziel', outcome: 'Abgelehnt' }]
    let resolveFirstPage: ((value: Response) => void) | undefined
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/audit-events')) return new Promise<Response>(resolve => { resolveFirstPage = resolve })
      if (path.includes('/audit-events?')) return response({ items: secondPage, nextCursor: null })
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByRole('heading', { name: 'Stammdaten' })
    fireEvent.click(within(screen.getByRole('navigation', { name: 'System' })).getByRole('button', { name: 'Änderungshistorie' }))
    expect(await screen.findByText('Änderungshistorie wird geladen …')).toBeInTheDocument()
    await waitFor(() => expect(resolveFirstPage).toBeDefined())
    expect(fetchMock.mock.calls.some(call => String(call[0]) === '/api/v1/audit-events')).toBe(true)
    await act(async () => { resolveFirstPage?.(response({ items: firstPage, nextCursor: 'cursor-next' })) })

    expect(screen.getAllByRole('listitem').map(item => item.textContent)).toHaveLength(20)
    expect(screen.getAllByText(/Aktion \d+/).map(item => item.textContent)).toEqual(firstPage.map(item => item.action))
    expect(screen.getByText('Person 1')).toBeInTheDocument()
    expect(screen.getByText('Nicht angegeben')).toBeInTheDocument()
    expect(screen.queryByText(/\bID\s*\d+/)).not.toBeInTheDocument()
    const moreButton = screen.getByRole('button', { name: 'Mehr laden' })
    moreButton.focus()
    fireEvent.click(moreButton)
    expect(document.querySelector('.audit-history-announcement')).toHaveTextContent('Weitere Aktivitäten werden geladen.')
    expect(document.activeElement).toBe(moreButton)
    const secondCall = fetchMock.mock.calls.find(call => String(call[0]).includes('/audit-events?'))
    expect(secondCall?.[0]).toBe('/api/v1/audit-events?cursor=cursor-next')
    expect(String(secondCall?.[0])).not.toContain('offset')
    expect(String(secondCall?.[0])).not.toContain('limit')
    expect(await screen.findByText('Letzte Aktion')).toBeInTheDocument()
    expect(screen.getAllByRole('listitem')).toHaveLength(21)
    expect(screen.getByRole('button', { name: 'Ende des Verlaufs erreicht' })).toBeDisabled()
    expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument()
    expect(document.querySelector('.audit-history-announcement')).toHaveTextContent('Ende des Verlaufs erreicht.')
  })

  it('shows empty and retryable initial audit errors, then keeps rows and retries a failed next page', async () => {
    let auditRequestCount = 0
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.includes('/audit-events')) {
        auditRequestCount++
        if (auditRequestCount === 1) throw new Error('network failure')
        if (auditRequestCount === 2) return response({ items: [], nextCursor: null })
        if (auditRequestCount === 3) return response({ items: [{ timestamp: Date.UTC(2026, 0, 1), principal: 'Admin', action: 'Profil geändert', target: 'Profil', outcome: 'Erfolgreich' }], nextCursor: 'next' })
        if (auditRequestCount === 4) throw new Error('next page unavailable')
        return response({ items: [{ timestamp: Date.UTC(2026, 0, 2), principal: null, action: 'Sitzung beendet', target: 'Sitzung', outcome: 'Erfolgreich' }], nextCursor: null })
      }
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    await screen.findByRole('heading', { name: 'Stammdaten' })
    fireEvent.click(within(screen.getByRole('navigation', { name: 'System' })).getByRole('button', { name: 'Änderungshistorie' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Die Änderungshistorie konnte nicht geladen werden.')
    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }))
    expect(await screen.findByText('Es gibt keine protokollierten Aktivitäten aus der aktuellen Laufzeit.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Stammdaten' }))
    fireEvent.click(within(screen.getByRole('navigation', { name: 'System' })).getByRole('button', { name: 'Änderungshistorie' }))
    expect(await screen.findByRole('button', { name: 'Mehr laden' })).toBeInTheDocument()
    expect(screen.getByText('Profil geändert')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Die bisher geladenen Aktivitäten bleiben erhalten.')
    expect(screen.getByText('Profil geändert')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Erneut versuchen' })).toBeEnabled()
    expect(document.querySelector('.audit-history-announcement')).toHaveTextContent('Weitere Aktivitäten konnten nicht geladen werden.')

    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }))
    expect(await screen.findByText('Sitzung beendet')).toBeInTheDocument()
    expect(screen.getAllByRole('listitem')).toHaveLength(2)
    expect(screen.queryByRole('button', { name: 'Erneut versuchen' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ende des Verlaufs erreicht' })).toBeDisabled()
  })

  it('sends bodyless mutation requests without JSON headers or payloads', async () => {
    const fetchMock = vi.fn(async (_input: RequestInfo | URL, _init?: RequestInit) => response(undefined, 204))
    vi.stubGlobal('fetch', fetchMock)
    const api = new Api()
    api.csrf = 'csrf'
    await api.request('/groups/1/members/USER/2', 'PUT')
    await api.request('/groups/1/members/USER/2', 'DELETE')
    await api.request('/roles/1/authorities/RIGHT/2', 'DELETE')
    await api.request('/secured-objects/demo.document/1', 'DELETE')
    await api.request('/users/1', 'DELETE')
    await api.request('/auth/logout', 'POST')
    for (const [, init] of fetchMock.mock.calls as [RequestInfo | URL, RequestInit][]) {
      expect(init?.body).toBeUndefined()
      expect(init?.headers).not.toHaveProperty('Content-Type')
      expect(init?.credentials).toBe('same-origin')
    }
  })

  it('reports an unreadable server response without exposing a JSON parser error', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: false, status: 502, json: async () => { throw new SyntaxError('Unexpected token <') } } as unknown as Response)))
    const api = new Api()

    await expect(api.current()).rejects.toThrow('Die Serverantwort konnte nicht gelesen werden.')
    await expect(api.bootstrap()).rejects.toThrow('Die Anmeldung ist momentan nicht erreichbar.')
  })

  it('turns network failures during password/auth requests into readable connection messages', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('Failed to fetch') }))
    const api = new Api()
    api.csrf = 'csrf'

    await expect(api.request('/auth/password', 'POST', { oldPassword: 'old', newPassword: 'new-password' }))
      .rejects.toThrow('Der Server ist nicht erreichbar. Bitte prüfen Sie die Verbindung und versuchen Sie es erneut.')
    await expect(api.bootstrap())
      .rejects.toThrow('Der Anmeldedienst ist nicht erreichbar. Bitte prüfen Sie die Verbindung und versuchen Sie es erneut.')
  })
})

function response(body: unknown, status = 200): Response {
  return { ok: status >= 200 && status < 300, status, json: async () => body } as Response
}
