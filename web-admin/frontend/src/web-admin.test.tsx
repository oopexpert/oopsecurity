import { beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { Api } from './api'
import { App } from './web-admin'

describe('Security Web Admin interactions', () => {
  beforeEach(() => {
    cleanup()
    vi.restoreAllMocks()
    localStorage.clear()
    sessionStorage.clear()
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
    fireEvent.change(screen.getByLabelText(/Aktuelles Passwort/), { target: { value: 'initial-password' } })
    fireEvent.change(screen.getByLabelText(/Neues Passwort/), { target: { value: 'new-password-123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Passwort ändern' }))
    expect(await screen.findByText('security_admin')).toBeInTheDocument()
    await screen.findByText('Benutzerkonto')
    expect(screen.queryByText(/\bID\s*1\b/)).not.toBeInTheDocument()
    expect(document.body.textContent).not.toContain('"password"')
  })

  it('requires explicit reset confirmation, supports Escape and does not store authentication in browser storage', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => String(input).endsWith('/auth/current')
      ? response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      : String(input).endsWith('/users/1') ? response({ id: 1 }) : String(input).endsWith('/admin/reset') ? response({ operationId: 'id', status: 'PENDING' }, 202) : String(input).endsWith('/admin/reset/id') ? response({ status: 'COMPLETED' }) : response([]))
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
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
    fireEvent.change(screen.getByLabelText('Einträge verwalten'), { target: { value: 'groups' } })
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
    expect(screen.getByRole('heading', { name: 'Benutzer' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Benutzer anlegen' })).not.toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Einträge verwalten'), { target: { value: 'groups' } })
    fireEvent.click(screen.getByRole('button', { name: 'Neu anlegen' }))
    fireEvent.change(screen.getByLabelText(/Name/), { target: { value: 'Evaluators' } })
    fireEvent.click(screen.getByRole('button', { name: 'Gruppe anlegen' }))
    expect(await screen.findByText('Gruppe: Evaluators')).toBeInTheDocument()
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
    expect(await screen.findByText('Benutzer: Alice Demo')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }))
    fireEvent.change(screen.getByLabelText('Benutzername'), { target: { value: 'Unsaved name' } })
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
    expect(screen.getByText('Benutzer: Alice Demo')).toBeInTheDocument()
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
    await screen.findByText('Benutzer: admin')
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
    expect(await screen.findByText('Zugriff nicht erlaubt')).toBeInTheDocument()
    allowed = true
    fireEvent.click(screen.getByRole('button', { name: 'Abfrage ausführen' }))
    expect(await screen.findByText('Zugriff erlaubt')).toBeInTheDocument()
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
    fireEvent.change(screen.getByRole('searchbox', { name: 'Abgesichertes Objekt' }), { target: { value: 'SecuritySystem' } })
    expect(screen.getByRole('option', { name: 'SecuritySystem (Systemobjekt)' })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'de.oopexpert.security.domain.model.SecuritySystem|1' } })
    expect(await screen.findByRole('searchbox', { name: 'Recht oder Rolle' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Prüfteam (Rolle)' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Dokument lesen (Recht)' })).not.toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Recht oder Rolle Treffer'), { target: { value: 'ROLE|10' } })
    fireEvent.click(screen.getByRole('button', { name: 'Berechtigung erteilen' }))

    await screen.findByText('Berechtigung wurde erteilt.')
    expect(await screen.findByText(/Redaktion · Prüfteam · SecuritySystem/)).toBeInTheDocument()
    expect(grantedBody).toEqual({ subject: { type: 'GROUP', value: 8 }, authority: { type: 'ROLE', value: 10 }, target: { typeId: 'de.oopexpert.security.domain.model.SecuritySystem', id: 1 } })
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
    expect(screen.getByRole('option', { name: 'SecuritySystem (Systemobjekt)' })).toBeInTheDocument()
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

    if (transition === 'kind') fireEvent.change(screen.getByLabelText('Einträge verwalten'), { target: { value: 'groups' } })
    else fireEvent.click(screen.getByRole('button', { name: 'Beziehungen' }))

    expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('Nicht gespeicherte Eingaben'))
    if (transition === 'kind') {
      expect(screen.getByLabelText('Einträge verwalten')).toHaveValue('users')
      expect(screen.getByDisplayValue(formMode === 'create' ? 'Unsaved user' : 'Unsaved edit')).toBeInTheDocument()
    } else {
      expect(screen.getByRole('heading', { name: 'Datensätze' })).toBeInTheDocument()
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
    fireEvent.change(screen.getByLabelText('Einträge verwalten'), { target: { value: 'groups' } })
    expect(window.confirm).not.toHaveBeenCalled()
    expect(screen.getByLabelText('Einträge verwalten')).toHaveValue('groups')
  })

  it('manages relations using readable, type-scoped selections and asks before removal', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: { value: 5 }, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: { value: 3 }, name: 'Redaktion', members: [] }])
      if (path.endsWith('/rights')) return response([{ id: { value: 9 }, name: 'Dokument lesen' }])
      if (path.endsWith('/roles')) return response([{ id: { value: 4 }, name: 'Prüfteam', containedRights: [] }])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [] })
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'PUT') return response(undefined, 204)
      return response([])
    })
    vi.stubGlobal('fetch', fetchMock)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Beziehungen' }))
    await screen.findByRole('option', { name: 'Redaktion' })
    expect(screen.getByRole('option', { name: 'Alice Demo' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /\b3\b|\b5\b/ })).not.toBeInTheDocument()
    fireEvent.change(screen.getByRole('combobox', { name: 'Gruppe' }), { target: { value: '3' } })
    fireEvent.change(screen.getByLabelText('Mitglied'), { target: { value: '5' } })
    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung hinzufügen' }))
    await screen.findByText('Zuordnung wurde hinzugefügt.')
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/groups/3/members/USER/5') && call[1]?.method === 'PUT')).toBe(true)
    fireEvent.click(screen.getByRole('radio', { name: 'Entfernen' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Zuordnung entfernen' })).toBeEnabled())
    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung entfernen' }))
    expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('Redaktion'))
    expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/groups/3/members/USER/5') && call[1]?.method === 'DELETE')).toBe(false)
  })

  it('updates and removes an existing group relationship from its resolved label', async () => {
    let members: { type: string; value: number }[] = [{ type: 'USER', value: 5 }]
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path.endsWith('/auth/current')) return response({ login: { username: 'admin', userId: 1 }, csrfToken: 'session' })
      if (path.endsWith('/users/1')) return response({ id: 1 })
      if (path.endsWith('/users')) return response([{ id: { value: 5 }, name: 'Alice Demo' }])
      if (path.endsWith('/groups')) return response([{ id: { value: 3 }, name: 'Redaktion', members }])
      if (path.endsWith('/rights')) return response([])
      if (path.endsWith('/roles')) return response([])
      if (path.endsWith('/secured-objects/catalog')) return response({ items: [] })
      if (path.endsWith('/groups/3/members/USER/5') && init?.method === 'DELETE') { members = []; return response(undefined, 204) }
      return response([])
    })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)
    fireEvent.click(await screen.findByRole('button', { name: 'Beziehungen' }))
    fireEvent.change(await screen.findByRole('combobox', { name: 'Gruppe' }), { target: { value: '3' } })
    await screen.findByRole('button', { name: 'Zuordnung entfernen' })
    expect(screen.getAllByText('Alice Demo')).not.toHaveLength(0)
    fireEvent.click(screen.getByRole('button', { name: 'Zuordnung entfernen' }))
    expect(window.confirm).toHaveBeenCalledWith(expect.stringContaining('Redaktion'))
    await waitFor(() => expect(fetchMock.mock.calls.some(call => String(call[0]).endsWith('/groups/3/members/USER/5') && call[1]?.method === 'DELETE')).toBe(true))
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
    fireEvent.change(await screen.findByLabelText('Demo-Objekt'), { target: { value: '1' } })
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
    fireEvent.change(await screen.findByLabelText('Einträge verwalten'), { target: { value: 'groups' } })
    expect(await screen.findByText('Gruppe: Redaktion')).toBeInTheDocument()

    resolveUsers!(response([{ id: 11, name: 'Veralteter Benutzer' }]))
    await waitFor(() => expect(screen.queryByText('Veralteter Benutzer')).not.toBeInTheDocument())
    expect(screen.getByText('Gruppe: Redaktion')).toBeInTheDocument()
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
    fireEvent.click(screen.getByRole('button', { name: 'Beziehungen' }))
    await screen.findByRole('heading', { name: 'Zuordnungen verwalten' })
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

    await waitFor(() => expect(screen.queryByText('Zugriff erlaubt')).not.toBeInTheDocument())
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
    expect(await screen.findByText('Zugriff erlaubt')).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Abgesichertes Objekt Treffer'), { target: { value: 'demo.document|2' } })
    expect(screen.queryByText('Zugriff erlaubt')).not.toBeInTheDocument()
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
    fireEvent.click(await screen.findByRole('button', { name: 'Beziehungen' }))
    fireEvent.change(await screen.findByRole('combobox', { name: 'Gruppe' }), { target: { value: '3' } })

    expect(await screen.findByText('Zuordnung kann nicht zugeordnet werden')).toBeInTheDocument()
    expect(screen.getByText('Die zugehörigen Daten fehlen. Laden Sie die Referenzen neu; bis dahin ist das Entfernen gesperrt.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Zuordnung entfernen' })).toBeDisabled()
    expect(requestMethods).not.toContain('DELETE')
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
    fireEvent.click(await screen.findByRole('button', { name: 'Zustand zurücksetzen' }))
    fireEvent.click(screen.getByRole('button', { name: 'Bestätigen und zurücksetzen' }))
    const dialog = screen.getByRole('dialog')
    await waitFor(() => expect(dialog).toHaveAttribute('aria-busy', 'true'))
    expect(document.activeElement).toBe(dialog)
    fireEvent.keyDown(document, { key: 'Tab' })
    expect(document.activeElement).toBe(dialog)
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument(), { timeout: 2000 })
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
