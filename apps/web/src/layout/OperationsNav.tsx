import { NavLink, useLocation } from 'react-router-dom'
import { useActor } from '../auth/actor-context'

type OpsLink = {
  to: string
  label: string
  end?: boolean
  reviewFilter?: boolean
}

const baseLinks: OpsLink[] = [
  { to: '/operations', label: 'Overview', end: true },
  { to: '/operations/work-items', label: 'Work items' },
]

export function OperationsNav({ onNavigate }: { onNavigate?: () => void }) {
  const { persona, personasEnabled } = useActor()
  const location = useLocation()
  const reviewTypeActive =
    location.pathname.startsWith('/operations/work-items') &&
    new URLSearchParams(location.search).get('type') === 'REVIEW'

  const showReviewsShortcut =
    !personasEnabled ||
    persona.role === 'claims-reviewer' ||
    persona.role === 'claims-checker' ||
    persona.role === 'platform-admin' ||
    persona.role === 'claims-operator'

  const links: OpsLink[] = showReviewsShortcut
    ? [
        ...baseLinks,
        {
          to: '/operations/work-items?type=REVIEW',
          label: 'Reviews',
          reviewFilter: true,
        },
      ]
    : baseLinks

  return (
    <nav className="app-nav" aria-label="Operations">
      <ul>
        {links.map((link) => (
          <li key={link.to}>
            <NavLink
              to={link.to}
              end={link.end}
              className={({ isActive }) => {
                const active = link.reviewFilter
                  ? reviewTypeActive
                  : link.to === '/operations/work-items'
                    ? isActive && !reviewTypeActive
                    : isActive
                return active ? 'app-nav__link app-nav__link--active' : 'app-nav__link'
              }}
              onClick={onNavigate}
            >
              {link.label}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}
