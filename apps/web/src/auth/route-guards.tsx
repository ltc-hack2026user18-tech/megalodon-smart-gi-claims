import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import { useActor } from './actor-context'
import {
  isWorkforcePersona,
  workspaceHomeForPersona,
} from './demo-workspace'
import type { PersonaRole } from './development-personas'

const WORKFORCE_ROLES: PersonaRole[] = [
  'claims-operator',
  'claims-reviewer',
  'claims-checker',
  'payout-operator',
  'security-auditor',
  'platform-admin',
]

const AUDIT_ROLES: PersonaRole[] = ['security-auditor', 'platform-admin']
const REVIEW_ROLES: PersonaRole[] = [
  'claims-reviewer',
  'claims-checker',
  'platform-admin',
]

export function RequireRoles({
  roles,
  children,
  fallback = null,
}: {
  roles: PersonaRole[]
  children: ReactNode
  fallback?: ReactNode
}) {
  const { persona, personasEnabled } = useActor()
  if (!personasEnabled) {
    return children
  }
  if (!roles.includes(persona.role)) {
    return fallback
  }
  return children
}

/** Ops shell: wrong workspace → home for current persona (not a dead-end page). */
export function RequireWorkforce({ children }: { children: ReactNode }) {
  const { persona, personasEnabled } = useActor()
  if (!personasEnabled) {
    return children
  }
  if (WORKFORCE_ROLES.includes(persona.role)) {
    return children
  }
  return <Navigate to={workspaceHomeForPersona(persona)} replace />
}

/**
 * Audit/review: customers bounce to customer home; other ops roles still see
 * not-authorized so maker-checker boundaries stay visible in demos.
 */
export function RequireAudit({ children }: { children: ReactNode }) {
  const { persona, personasEnabled } = useActor()
  if (!personasEnabled) {
    return children
  }
  if (AUDIT_ROLES.includes(persona.role)) {
    return children
  }
  if (!isWorkforcePersona(persona)) {
    return <Navigate to={workspaceHomeForPersona(persona)} replace />
  }
  return <Navigate to="/not-authorized" replace />
}

export function RequireReview({ children }: { children: ReactNode }) {
  const { persona, personasEnabled } = useActor()
  if (!personasEnabled) {
    return children
  }
  if (REVIEW_ROLES.includes(persona.role)) {
    return children
  }
  if (!isWorkforcePersona(persona)) {
    return <Navigate to={workspaceHomeForPersona(persona)} replace />
  }
  return <Navigate to="/not-authorized" replace />
}

export function RequireCustomer({ children }: { children: ReactNode }) {
  const { persona, personasEnabled } = useActor()
  if (!personasEnabled) {
    return children
  }
  if (persona.role === 'customer') {
    return children
  }
  return <Navigate to={workspaceHomeForPersona(persona)} replace />
}
