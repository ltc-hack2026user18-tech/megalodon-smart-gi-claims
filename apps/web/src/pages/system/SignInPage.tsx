import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useActor } from '../../auth/actor-context'
import {
  listDemoPersonas,
  signInAs,
  type DemoPersonaOption,
} from '../../auth/demo-session'
import { Button } from '../../components/Button'
import { ErrorSummary } from '../../components/ErrorSummary'
import { PageHeader } from '../../components/PageHeader'
import { TextField } from '../../components/TextField'
import { usePageTitle } from '../../hooks/usePageTitle'

/**
 * Sign-in for publicly reachable demonstration deployments.
 *
 * The server decides which roles a persona carries and signs them into a
 * short-lived token. Choosing a persona here is a request, not an assertion.
 */
export function SignInPage() {
  usePageTitle('Sign in')
  const navigate = useNavigate()
  const { setPersonaId } = useActor()
  const [personas, setPersonas] = useState<DemoPersonaOption[]>([])
  const [personaId, setSelectedPersona] = useState('')
  const [passcode, setPasscode] = useState('')
  const [errors, setErrors] = useState<string[]>([])
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    let active = true
    listDemoPersonas()
      .then((available) => {
        if (!active) return
        setPersonas(available)
        setSelectedPersona(available[0]?.id ?? '')
      })
      .catch(() => {
        if (active) setErrors(['Demonstration identities could not be loaded.'])
      })
    return () => {
      active = false
    }
  }, [])

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    setErrors([])
    if (!personaId) {
      setErrors(['Choose who you want to sign in as'])
      return
    }
    if (!passcode.trim()) {
      setErrors(['Enter the demonstration access code'])
      return
    }
    setSubmitting(true)
    try {
      const session = await signInAs(personaId, passcode.trim())
      setPersonaId(session.personaId)
      navigate('/', { replace: true })
    } catch (caught) {
      setErrors([
        caught instanceof Error ? caught.message : 'Sign in could not be completed.',
      ])
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page page--narrow page--transaction">
      <p className="section-eyebrow">Smart GI Claims</p>
      <PageHeader
        title="Sign in to the demonstration"
        description="Synthetic prototype using demo data only. Access is issued as a signed, time-limited session."
      />
      <ErrorSummary errors={errors} />
      <form className="stack" onSubmit={onSubmit} noValidate>
        <div className="field">
          <label htmlFor="persona">Sign in as</label>
          <p className="field__hint">
            Roles are granted by the server, not chosen by this browser.
          </p>
          <select
            id="persona"
            className="field__control"
            value={personaId}
            onChange={(event) => setSelectedPersona(event.target.value)}
          >
            {personas.map((persona) => (
              <option key={persona.id} value={persona.id}>
                {persona.label}
                {persona.roles.length > 0 ? ` — ${persona.roles.join(', ')}` : ''}
              </option>
            ))}
          </select>
        </div>
        <TextField
          id="passcode"
          name="passcode"
          label="Access code"
          type="password"
          autoComplete="current-password"
          hint="Provided with the demonstration link."
          value={passcode}
          onChange={(event) => setPasscode(event.target.value)}
        />
        <div className="action-row">
          <Button type="submit" pending={submitting} pendingLabel="Signing in…">
            Sign in
          </Button>
        </div>
      </form>
      <p className="fine-print">
        No real identity, payment, or policy data is used. A licensed insurer remains
        responsible for regulated cover, claims, and payouts.
      </p>
    </div>
  )
}
