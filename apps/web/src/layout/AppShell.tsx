import { useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import desktopLogo from '../assets/logos/Lloyds-desktop.svg'
import mobileLogo from '../assets/logos/Lloyds-mobile.svg'
import menuIcon from '../assets/icons/menu.svg'
import closeIcon from '../assets/icons/close.svg'
import { CustomerNav } from './CustomerNav'
import { OperationsNav } from './OperationsNav'
import { PersonaSelect } from './PersonaSelect'

type ShellMode = 'customer' | 'operations'

export function AppShell({
  mode,
  children,
}: {
  mode: ShellMode
  children: ReactNode
}) {
  const [menuOpen, setMenuOpen] = useState(false)
  const productLabel =
    mode === 'customer' ? 'Weather Income Shield' : 'Smart GI Claims Operations'

  return (
    <>
      <a className="skip-link" href="#main-content">
        Skip to main content
      </a>
      <header className="app-header">
        <div className="app-header__inner">
          <div className="app-header__brand">
            <Link
              className="app-header__logo-link"
              to={mode === 'customer' ? '/customer/quote' : '/operations'}
              aria-label={`${productLabel} home`}
            >
              <picture className="app-header__logo-picture">
                <source media="(min-width: 768px)" srcSet={desktopLogo} />
                <img
                  src={mobileLogo}
                  alt="Lloyds Bank"
                  className="app-header__logo"
                />
              </picture>
            </Link>
            <div className="app-header__product-lockup">
              <p className="app-header__eyebrow">
                {mode === 'customer' ? 'Parametric weather cover' : 'Insurer workspace'}
              </p>
              <p className="app-header__product">{productLabel}</p>
            </div>
          </div>
          <button
            type="button"
            className="app-header__menu-button"
            aria-expanded={menuOpen}
            aria-controls="mobile-nav"
            onClick={() => setMenuOpen((open) => !open)}
          >
            <img
              src={menuOpen ? closeIcon : menuIcon}
              alt=""
              aria-hidden="true"
              width={24}
              height={24}
            />
            <span>{menuOpen ? 'Close menu' : 'Open menu'}</span>
          </button>
          <div className="app-header__desktop-nav">
            {mode === 'customer' ? <CustomerNav /> : <OperationsNav />}
            <PersonaSelect />
          </div>
        </div>
        {menuOpen ? (
          <div id="mobile-nav" className="app-header__mobile-nav">
            {mode === 'customer' ? (
              <CustomerNav onNavigate={() => setMenuOpen(false)} />
            ) : (
              <OperationsNav onNavigate={() => setMenuOpen(false)} />
            )}
            <PersonaSelect />
          </div>
        ) : null}
      </header>
      <main id="main-content" className="app-main">
        {children}
      </main>
      <footer className="app-footer">
        <div className="app-footer__inner">
          <p>
            Prototype using synthetic demonstration data only. A licensed insurer
            remains responsible for regulated cover, claims, and payouts.
          </p>
          <p className="app-footer__meta">Smart GI Claims · Prototype</p>
        </div>
      </footer>
    </>
  )
}
