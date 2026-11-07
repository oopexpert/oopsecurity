import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import App from './App'
import { demoGroups, demoUsers, permissionExamples } from '../data/demoData'

function navigateTo(label: string) {
  const navigation = screen.getByRole('navigation', { name: 'Showcase-Bereiche' })
  fireEvent.click(within(navigation).getByRole('button', { name: new RegExp(label, 'i') }))
}

afterEach(cleanup)

describe('Security showcase demo boundaries', () => {
  it('keeps the demo notice visible during navigation and resets volatile state', () => {
    render(<App />)
    expect(screen.getByRole('note')).toHaveTextContent('Du bist in einer Demo')
    navigateTo('Benutzer & Gruppen')
    fireEvent.click(screen.getByRole('button', { name: /Beispiel-Mitglied hinzufügen/ }))
    expect(screen.getByText('Sam Beispiel')).toBeInTheDocument()
    expect(screen.getByRole('note')).toHaveTextContent('Keine Anmeldung oder Backend-Verbindung')
    fireEvent.click(screen.getByRole('button', { name: /Demo zurücksetzen/ }))
    expect(screen.getByRole('heading', { name: 'Sicherheit, die sich erklären lässt.' })).toBeInTheDocument()
    expect(screen.queryByText('Sam Beispiel')).not.toBeInTheDocument()
  })

  it('shows direct and nested group members as distinct kinds of membership', () => {
    render(<App />)
    navigateTo('Benutzer & Gruppen')
    expect(screen.getAllByText('Mira Beispiel')).toHaveLength(2)
    expect(screen.getByText(/DIREKTE GRUPPENMITGLIEDSCHAFT/)).toBeInTheDocument()
    expect(screen.getAllByText('Prüfkreis')).toHaveLength(3)
    expect(screen.getByText((_, element) => element?.tagName === 'P' && (element.textContent ?? '').includes('nicht zu direkten Mitgliedern'))).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Gruppe auswählen'), { target: { value: 'g-review' } })
    expect(screen.getAllByText('Alex Fiktiv')).toHaveLength(2)
    expect(screen.getAllByText('Plattformteam').length).toBeGreaterThanOrEqual(2)
    expect(screen.getByRole('list', { name: 'Mitgliedschaftspfad für Prüfkreis' })).toHaveTextContent('Prüfkreis')
    expect(screen.getByRole('list', { name: 'Mitgliedschaftspfad für Prüfkreis' })).toHaveTextContent('Plattformteam')
    expect(screen.getByRole('list', { name: 'Mitgliedschaftspfad für Prüfkreis' })).not.toHaveTextContent('Produktteam')
    fireEvent.change(screen.getByLabelText('Gruppe auswählen'), { target: { value: 'g-platform' } })
    expect(screen.getByRole('list', { name: 'Mitgliedschaftspfad für Plattformteam' })).toHaveTextContent('Noah Muster')
    expect(screen.getByRole('list', { name: 'Mitgliedschaftspfad für Plattformteam' })).not.toHaveTextContent('Prüfkreis')
  })

  it('shows a composed role hierarchy and labels the interaction as a view-only demo', () => {
    render(<App />)
    navigateTo('Rechte & Rollen')
    expect(screen.getByText('PROJECT_OVERVIEW_READ')).toBeInTheDocument()
    expect(screen.getAllByText('Dokumentenleser')).toHaveLength(2)
    expect(screen.getAllByText('DOCUMENT_READ')).toHaveLength(2)
    fireEvent.click(screen.getByRole('button', { name: /Untergeordnete Inhalte einklappen/ }))
    expect(screen.getAllByText('DOCUMENT_READ')).toHaveLength(1)
    expect(screen.getByText(/keine Rolle oder Berechtigung wurde tatsächlich verändert/)).toBeInTheDocument()
  })

  it('presents positive inherited and negative object-specific permission examples', () => {
    render(<App />)
    navigateTo('Objektberechtigungen')
    expect(screen.getByRole('status')).toHaveTextContent('Berechtigung im Beispiel vorhanden')
    expect(screen.getByText(/direktes Mitglied von Produktteam/)).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Prüfbeispiel auswählen'), { target: { value: 'denied' } })
    expect(screen.getByRole('status')).toHaveTextContent('Keine Berechtigung im Beispiel')
    expect(screen.getByText(/Ein Grant auf Projekt Aurora gilt nicht für dieses Zielobjekt/)).toBeInTheDocument()
    expect(screen.getByText('Projekt Borealis · Finanzunterlagen')).toBeInTheDocument()
  })

  it('explains indirect last-administrator protection and protected system objects', () => {
    render(<App />)
    navigateTo('Selbstschutz')
    expect(screen.getByText(/auch dieser indirekte Pfad ist geschützt/i)).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Beispiel auswählen'), { target: { value: 'system' } })
    expect(screen.getByRole('heading', { name: /Systemobjekt geschützt/ })).toBeInTheDocument()
    expect(screen.getByText(/keine Aktion ausgeführt/i)).toBeInTheDocument()
  })

  it('simulates configurable account lockout without asking for credentials', () => {
    render(<App />)
    navigateTo('Login-Schutz')
    expect(screen.getAllByText('15', { selector: 'strong' })).toHaveLength(2)
    expect(screen.queryByLabelText(/Passwort|Token/i)).not.toBeInTheDocument()
    const attemptButton = screen.getByRole('button', { name: /Fehlversuch simulieren/ })
    for (let index = 0; index < 5; index += 1) fireEvent.click(attemptButton)
    expect(screen.getByRole('button', { name: /Konto im Beispiel gesperrt/ })).toBeDisabled()
    expect(screen.getByRole('status', { name: 'Demo-Sperrstatus' })).toHaveTextContent('15 Minuten gesperrt')
    expect(screen.getByRole('status', { name: 'Generische Login-Antwort' })).toHaveTextContent('Anmeldung nicht möglich. Bitte prüfe deine Angaben.')
    fireEvent.click(screen.getByRole('button', { name: /Demo zurücksetzen/ }))
    navigateTo('Login-Schutz')
    expect(screen.getByText('0 von 5')).toBeInTheDocument()
  })

  it('keeps the generic login response identical before and after the simulated lockout', () => {
    render(<App />)
    navigateTo('Login-Schutz')
    const genericResponse = screen.getByRole('status', { name: 'Generische Login-Antwort' }).textContent
    expect(genericResponse).toBe('ⓘDemo-Antwort: Anmeldung nicht möglich. Bitte prüfe deine Angaben.')
    const attemptButton = screen.getByRole('button', { name: /Fehlversuch simulieren/ })
    for (let index = 0; index < 5; index += 1) fireEvent.click(attemptButton)
    expect(screen.getByRole('status', { name: 'Generische Login-Antwort' }).textContent).toBe(genericResponse)
    expect(screen.getByRole('status', { name: 'Demo-Sperrstatus' })).toHaveTextContent('15 Minuten gesperrt')
    expect(screen.queryByLabelText(/Passwort|Token|Benutzername/i)).not.toBeInTheDocument()
  })

  it('states audit persistence separately from query access and web integration', () => {
    render(<App />)
    navigateTo('Audit & Integration')
    expect(screen.getByText(/gemeinsam mit der erfolgreichen Fachänderung gespeichert/)).toBeInTheDocument()
    expect(screen.getByText(/Denial oder Fehler/)).toBeInTheDocument()
    expect(screen.getByText(/Audit-Abfragen sind nicht Teil der Use-Case-API/)).toBeInTheDocument()
    expect(screen.getByText(/kein SSO-Anbieter/)).toBeInTheDocument()
    expect(screen.getByText(/Kein verteilter Web-Sessiondienst/)).toBeInTheDocument()
    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument()
  })

  it('uses only fictional static data and has no credential or persistence inputs', () => {
    render(<App />)
    expect(demoUsers.every((user) => /Beispiel|Muster|Fiktiv/.test(user.name))).toBe(true)
    expect(demoGroups.every((group) => group.users.every((id) => demoUsers.some((user) => user.id === id)))).toBe(true)
    expect(permissionExamples.every((example) => example.path.length > 0)).toBe(true)
    expect(screen.queryByLabelText(/Passwort|Token|E-Mail|Benutzername/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    expect(within(screen.getByRole('navigation', { name: 'Showcase-Bereiche' })).getAllByRole('button')).toHaveLength(7)
  })
})
