import { NavLink } from 'react-router-dom'

const links = [
  { to: '/customer/quote', label: 'Get cover' },
  { to: '/customer/policies', label: 'Your policies' },
] as const

export function CustomerNav({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <nav className="app-nav" aria-label="Customer">
      <ul>
        {links.map((link) => (
          <li key={link.to}>
            <NavLink
              to={link.to}
              className={({ isActive }) =>
                isActive ? 'app-nav__link app-nav__link--active' : 'app-nav__link'
              }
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
