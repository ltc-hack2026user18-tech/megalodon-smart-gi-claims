export type PersonaRole =
  | 'customer'
  | 'claims-operator'
  | 'claims-reviewer'
  | 'claims-checker'
  | 'payout-operator'
  | 'security-auditor'
  | 'platform-admin'

export type DevelopmentPersona = {
  id: string
  label: string
  role: PersonaRole
  actorRef: string
}

export const DEVELOPMENT_PERSONAS: readonly DevelopmentPersona[] = [
  {
    id: 'meera',
    label: 'Meera (policyholder)',
    role: 'customer',
    actorRef: 'customer:meera',
  },
  {
    id: 'arjun',
    label: 'Arjun (claims operator)',
    role: 'claims-operator',
    actorRef: 'claims-operator:arjun',
  },
  {
    id: 'reviewer-maker',
    label: 'Reviewer (maker)',
    role: 'claims-reviewer',
    actorRef: 'reviewer:maker',
  },
  {
    id: 'reviewer-checker',
    label: 'Reviewer (checker)',
    role: 'claims-checker',
    actorRef: 'reviewer:checker',
  },
  {
    id: 'payout-operator',
    label: 'Payout operator',
    role: 'payout-operator',
    actorRef: 'payout:operator',
  },
  {
    id: 'security-auditor',
    label: 'Security auditor',
    role: 'security-auditor',
    actorRef: 'security-auditor:audit',
  },
  {
    id: 'platform-admin',
    label: 'Platform administrator',
    role: 'platform-admin',
    actorRef: 'platform-admin:admin',
  },
] as const

export const DEFAULT_PERSONA = DEVELOPMENT_PERSONAS[0]
