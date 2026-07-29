import type { DevelopmentPersona, PersonaRole } from './development-personas'

const WORKFORCE_ROLES: ReadonlySet<PersonaRole> = new Set([
  'claims-operator',
  'claims-reviewer',
  'claims-checker',
  'payout-operator',
  'security-auditor',
  'platform-admin',
])

export function isWorkforceRole(role: PersonaRole): boolean {
  return WORKFORCE_ROLES.has(role)
}

export function isWorkforcePersona(persona: DevelopmentPersona): boolean {
  return isWorkforceRole(persona.role)
}

export function isReviewerPersona(persona: DevelopmentPersona): boolean {
  return persona.role === 'claims-reviewer' || persona.role === 'claims-checker'
}

export function workspaceHomeForPersona(persona: DevelopmentPersona): string {
  if (!isWorkforcePersona(persona)) {
    return '/customer/quote'
  }
  if (isReviewerPersona(persona)) {
    return '/operations/work-items?type=REVIEW'
  }
  return '/operations'
}

/** True when the pathname already belongs to the persona's workspace. */
export function pathMatchesPersonaWorkspace(
  pathname: string,
  persona: DevelopmentPersona,
): boolean {
  const inOperations = pathname === '/operations' || pathname.startsWith('/operations/')
  const inCustomer = pathname === '/customer' || pathname.startsWith('/customer/')
  if (isWorkforcePersona(persona)) {
    return inOperations
  }
  return inCustomer
}

function isReviewDecisionPath(pathname: string): boolean {
  return pathname.startsWith('/operations/reviews/')
}

function normalizePath(pathWithOptionalSearch: string): string {
  const [pathname, search = ''] = pathWithOptionalSearch.split('?')
  const normalizedPath =
    pathname.length > 1 && pathname.endsWith('/') ? pathname.slice(0, -1) : pathname
  if (!search) {
    return normalizedPath
  }
  const params = new URLSearchParams(search)
  params.sort()
  const sorted = params.toString()
  return sorted ? `${normalizedPath}?${sorted}` : normalizedPath
}

/**
 * Navigate to each persona's home when Demo identity changes.
 * Exception: maker ↔ checker on an open review decision page stays put
 * so the dual-control vote can finish on the same URL.
 */
export function nextPathAfterPersonaChange(
  pathname: string,
  nextPersona: DevelopmentPersona,
  search = '',
): string | null {
  const home = workspaceHomeForPersona(nextPersona)
  const current = normalizePath(`${pathname}${search}`)

  if (isReviewDecisionPath(pathname) && isReviewerPersona(nextPersona)) {
    return null
  }

  if (normalizePath(home) === current) {
    return null
  }

  return home
}
