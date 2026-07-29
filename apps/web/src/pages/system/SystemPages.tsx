import { Link } from 'react-router-dom'
import { useActor } from '../../auth/actor-context'
import { workspaceHomeForPersona } from '../../auth/demo-workspace'
import { PageHeader } from '../../components/PageHeader'
import { usePageTitle } from '../../hooks/usePageTitle'

export function NotAuthorizedPage() {
  usePageTitle('Not authorized')
  const { persona, personasEnabled } = useActor()
  const home = personasEnabled ? workspaceHomeForPersona(persona) : '/customer/quote'
  const homeLabel =
    home.startsWith('/operations') ? 'Return to operations' : 'Return to customer cover'

  return (
    <div className="page page--narrow">
      <PageHeader
        title="You cannot access this page"
        description="The current demo identity does not have permission for this action. Switch Demo identity, or return to your workspace home."
      />
      <Link className="text-link" to={home}>
        {homeLabel}
      </Link>
    </div>
  )
}

export function ServiceUnavailablePage() {
  usePageTitle('Service unavailable')
  return (
    <div className="page page--narrow">
      <PageHeader
        title="Service unavailable"
        description="Part of the platform is temporarily unavailable. If you were completing a purchase or claim action, wait a moment and check your policy status before trying again with the same action."
      />
      <Link className="text-link" to="/">
        Return home
      </Link>
    </div>
  )
}
