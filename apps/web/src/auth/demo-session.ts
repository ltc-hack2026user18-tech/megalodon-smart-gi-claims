/**
 * Demonstration identity session.
 *
 * On publicly reachable deployments the API refuses to trust an `X-Actor-Ref`
 * header and requires a signed bearer token instead. The browser exchanges a
 * shared demonstration passcode plus a persona identifier for a short-lived
 * token that the server signs; the client never decides its own roles.
 *
 * Switching persona re-mints a token through the same server endpoint, so the
 * demonstration stays fast without weakening the authorization model.
 *
 * The passcode is a shared, clearly-labelled demonstration credential, not a
 * personal one. It is held in sessionStorage so a persona switch does not
 * prompt again, and is cleared on sign out.
 */

const TOKEN_KEY = 'smartgi.demo.token'
const EXPIRY_KEY = 'smartgi.demo.tokenExpiresAt'
const PERSONA_KEY = 'smartgi.demo.personaId'
const PASSCODE_KEY = 'smartgi.demo.passcode'

export const DEMO_AUTH_ENABLED = import.meta.env.VITE_AUTH_MODE === 'demo'

export type DemoPersonaOption = {
  id: string
  label: string
  roles: string[]
}

type SessionResponse = {
  token: string
  actorRef: string
  personaId: string
  roles: string[]
  expiresAt: string
}

function read(key: string): string | null {
  try {
    return window.sessionStorage.getItem(key)
  } catch {
    return null
  }
}

function write(key: string, value: string): void {
  try {
    window.sessionStorage.setItem(key, value)
  } catch {
    // Ignore storage failures in restricted contexts.
  }
}

function remove(key: string): void {
  try {
    window.sessionStorage.removeItem(key)
  } catch {
    // Ignore storage failures in restricted contexts.
  }
}

/** Returns the bearer token when one is present and not expired. */
export function getDemoToken(): string | null {
  if (!DEMO_AUTH_ENABLED) return null
  const token = read(TOKEN_KEY)
  const expiresAt = read(EXPIRY_KEY)
  if (!token || !expiresAt) return null
  if (Date.parse(expiresAt) <= Date.now()) {
    clearDemoSession()
    return null
  }
  return token
}

export function getDemoPersonaId(): string | null {
  return read(PERSONA_KEY)
}

export function hasDemoPasscode(): boolean {
  return Boolean(read(PASSCODE_KEY))
}

export function clearDemoSession(): void {
  remove(TOKEN_KEY)
  remove(EXPIRY_KEY)
  remove(PERSONA_KEY)
  remove(PASSCODE_KEY)
}

export async function listDemoPersonas(): Promise<DemoPersonaOption[]> {
  const response = await fetch('/api/v1/demo/personas', {
    headers: { Accept: 'application/json' },
  })
  if (!response.ok) {
    throw new Error('Demonstration identities are unavailable.')
  }
  return (await response.json()) as DemoPersonaOption[]
}

async function requestSession(
  personaId: string,
  passcode: string,
): Promise<SessionResponse> {
  const response = await fetch('/api/v1/demo/sessions', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ personaId, passcode }),
  })
  if (response.status === 403 || response.status === 401) {
    throw new Error('That access code was not accepted.')
  }
  if (!response.ok) {
    throw new Error('Sign in could not be completed.')
  }
  return (await response.json()) as SessionResponse
}

/** Exchanges the passcode for a signed session and remembers both. */
export async function signInAs(
  personaId: string,
  passcode: string,
): Promise<SessionResponse> {
  const session = await requestSession(personaId, passcode)
  write(TOKEN_KEY, session.token)
  write(EXPIRY_KEY, session.expiresAt)
  write(PERSONA_KEY, session.personaId)
  write(PASSCODE_KEY, passcode)
  return session
}

/**
 * Re-mints a token for a different persona using the remembered passcode.
 * Returns false when no passcode is held, so the caller can prompt again.
 */
export async function switchDemoPersona(personaId: string): Promise<boolean> {
  const passcode = read(PASSCODE_KEY)
  if (!passcode) return false
  const session = await requestSession(personaId, passcode)
  write(TOKEN_KEY, session.token)
  write(EXPIRY_KEY, session.expiresAt)
  write(PERSONA_KEY, session.personaId)
  return true
}
