export const demoUsers = [
  { id: 'u-1', name: 'Mira Beispiel', role: 'Produktteam' },
  { id: 'u-2', name: 'Noah Muster', role: 'Plattformteam' },
  { id: 'u-3', name: 'Alex Fiktiv', role: 'Prüfteam' },
] as const

export const demoGroups = [
  { id: 'g-product', name: 'Produktteam', users: ['u-1'], groups: ['g-review'] },
  { id: 'g-review', name: 'Prüfkreis', users: ['u-3'], groups: ['g-platform'] },
  { id: 'g-platform', name: 'Plattformteam', users: ['u-2'], groups: [] },
] as const

export const permissionExamples = [
  {
    id: 'inherited',
    label: 'Dokument lesen · Produktbereich',
    subject: 'Mira Beispiel',
    target: 'Projekt Aurora · Dokumente',
    right: 'DOCUMENT_READ',
    allowed: true,
    path: ['Mira Beispiel ist direktes Mitglied von Produktteam', 'Produktteam erhält auf Projekt Aurora die Rolle Projektleser', 'Projektleser enthält DOCUMENT_READ'],
  },
  {
    id: 'direct',
    label: 'Bericht freigeben · Prüfbereich',
    subject: 'Alex Fiktiv',
    target: 'Projekt Aurora · Prüfberichte',
    right: 'REPORT_APPROVE',
    allowed: true,
    path: ['Alex Fiktiv erhält direkt die Rolle Prüfende auf Projekt Aurora', 'Prüfende enthält REPORT_APPROVE'],
  },
  {
    id: 'denied',
    label: 'Dokument lesen · Finanzbereich',
    subject: 'Mira Beispiel',
    target: 'Projekt Borealis · Finanzunterlagen',
    right: 'DOCUMENT_READ',
    allowed: false,
    path: ['Für Mira Beispiel ist auf Projekt Borealis kein passender Grant vorbereitet', 'Ein Grant auf Projekt Aurora gilt nicht für dieses Zielobjekt'],
  },
] as const

export const navigation = [
  { id: 'overview', label: 'Überblick', icon: '◫' },
  { id: 'groups', label: 'Benutzer & Gruppen', icon: '◎' },
  { id: 'roles', label: 'Rechte & Rollen', icon: '◇' },
  { id: 'permissions', label: 'Objektberechtigungen', icon: '⌁' },
  { id: 'protection', label: 'Selbstschutz', icon: '⬡' },
  { id: 'login', label: 'Login-Schutz', icon: '◷' },
  { id: 'boundaries', label: 'Audit & Integration', icon: '↗' },
] as const

export type PageId = (typeof navigation)[number]['id']
