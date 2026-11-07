export type Login = { userId: number; username: string; loginTimestamp: number }
type ApiErrorPayload = { error?: { code?: string; message?: string } }

export class ApiError extends Error {
  constructor(message: string, readonly code?: string) {
    super(message)
    this.name = 'ApiError'
  }
}

export class Api {
  csrf = ''

  async request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (body !== undefined) headers['Content-Type'] = 'application/json'
    if (method !== 'GET' && !path.startsWith('/admin/reset/')) headers['X-CSRF-Token'] = this.csrf
    let response: Response
    try {
      response = await fetch(`/api/v1${path}`, { method, headers, credentials: 'same-origin', body: body === undefined ? undefined : JSON.stringify(body) })
    } catch {
      throw new ApiError('Der Server ist nicht erreichbar. Bitte prüfen Sie die Verbindung und versuchen Sie es erneut.')
    }
    if (response.status === 204) return undefined as T
    const payload = await readJson<T & ApiErrorPayload>(response, 'Die Serverantwort konnte nicht gelesen werden.')
    if (!response.ok) throw new ApiError(payload.error?.message ?? 'Die Anfrage ist fehlgeschlagen.', payload.error?.code)
    return payload
  }

  async bootstrap(): Promise<void> {
    let response: Response
    try {
      response = await fetch('/api/v1/auth/bootstrap', { credentials: 'same-origin', cache: 'no-store' })
    } catch {
      throw new ApiError('Der Anmeldedienst ist nicht erreichbar. Bitte prüfen Sie die Verbindung und versuchen Sie es erneut.')
    }
    if (!response.ok) throw new ApiError('Die Anmeldung ist momentan nicht erreichbar.')
    const payload = await readJson<{ csrfToken: string }>(response, 'Der Anmeldedienst hat eine ungültige Antwort gesendet.')
    this.csrf = payload.csrfToken
  }

  async current(): Promise<{ login: Login | null; csrfToken?: string }> {
    const result = await this.request<{ login: Login | null; csrfToken?: string }>('/auth/current')
    if (result.csrfToken) this.csrf = result.csrfToken
    return result
  }

  async login(username: string, password: string): Promise<Login> {
    await this.bootstrap()
    const result = await this.request<{ login: Login; csrfToken: string }>('/auth/login', 'POST', { username, password })
    this.csrf = result.csrfToken
    return result.login
  }
}

async function readJson<T>(response: Response, errorMessage: string): Promise<T> {
  try {
    return await response.json() as T
  } catch {
    throw new ApiError(errorMessage)
  }
}
