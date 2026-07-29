import { type FormEvent, useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import { idempotencyKeyForIntent } from '../../api/idempotency'
import {
  getPolicyAutomation,
  getPolicyNotifications,
  getPolicyState,
  getPolicyTimeline,
  initiatePayout,
  listProducts,
  pauseAutomation,
  resumeAutomation,
  submitObservation,
} from '../../api/services'
import { savePolicyObservation } from '../../api/session-store'
import type {
  PolicyAutomation,
  PolicyNotifications,
  PolicyState,
  PolicyTimeline,
  Product,
} from '../../api/types'
import { statusLabel } from '../../content/status-labels'
import { Button } from '../../components/Button'
import { DefinitionList, LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { RainfallGauge } from '../../components/RainfallGauge'
import { StatusPill } from '../../components/StatusPill'
import { Timeline } from '../../components/Timeline'
import { useActor } from '../../auth/actor-context'
import { usePageTitle } from '../../hooks/usePageTitle'

type ObservationPreset = 'threshold-met' | 'below-threshold' | 'outside-window' | 'duplicate'

const PRESET_VALUES: Record<
  Exclude<ObservationPreset, 'duplicate'>,
  { rainfallMillimetres: number; label: string; observedAt?: string }
> = {
  'threshold-met': {
    rainfallMillimetres: 58,
    label: 'Trigger met (58 mm)',
  },
  'below-threshold': {
    rainfallMillimetres: 32,
    label: 'Below threshold (32 mm)',
  },
  'outside-window': {
    rainfallMillimetres: 58,
    observedAt: '2020-01-01T00:00:00.000Z',
    label: 'Outside cover window',
  },
}

function observedAtForPreset(
  preset: Exclude<ObservationPreset, 'duplicate'>,
): string {
  return PRESET_VALUES[preset].observedAt ?? new Date().toISOString()
}

export function PolicyOpsPage() {
  const { policyId = '' } = useParams()
  const { persona } = useActor()
  const [state, setState] = useState<PolicyState | null>(null)
  const [timeline, setTimeline] = useState<PolicyTimeline | null>(null)
  const [notifications, setNotifications] = useState<PolicyNotifications | null>(null)
  const [automation, setAutomation] = useState<PolicyAutomation | null>(null)
  const [loading, setLoading] = useState(true)
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [pauseReason, setPauseReason] = useState('sha256:ops-pause-reason')
  const [lastEventId, setLastEventId] = useState('weather-event-demo')
  const [submitting, setSubmitting] = useState(false)
  const [products, setProducts] = useState<Product[]>([])
  usePageTitle('Policy operations')

  const reload = useCallback(async () => {
    const [policyState, policyTimeline, policyNotifications, policyAutomation] =
      await Promise.all([
        getPolicyState(policyId),
        getPolicyTimeline(policyId),
        getPolicyNotifications(policyId),
        getPolicyAutomation(policyId),
      ])
    setState(policyState)
    setTimeline(policyTimeline)
    setNotifications(policyNotifications)
    setAutomation(policyAutomation)
  }, [policyId])

  useEffect(() => {
    async function load() {
      try {
        await reload()
      } catch (caught) {
        setError(
          caught instanceof ApiClientError
            ? caught.ui.message
            : 'Policy operations could not be loaded.',
        )
      } finally {
        setLoading(false)
      }
    }
    void load()
  }, [reload])

  useEffect(() => {
    let active = true
    listProducts()
      .then((available) => {
        if (active) setProducts(available)
      })
      .catch(() => {
        /* trigger terms fall back to the policy record; not demo blocking */
      })
    return () => {
      active = false
    }
  }, [])

  const observation = useMemo(() => {
    if (!timeline) return null
    const entry = [...timeline.entries]
      .reverse()
      .find((item) => item.action === 'SUBMIT_OBSERVATION')
    return entry
  }, [timeline])
  const [submittedObservation, setSubmittedObservation] = useState<{
    rainfallMillimetres: number
    observedAt: string
    outcome: string | null | undefined
  } | null>(null)

  async function submitPreset(preset: ObservationPreset) {
    if (automation?.paused) {
      setError('Automation is paused. Resume before submitting a new observation.')
      return
    }
    setSubmitting(true)
    setError(null)
    setMessage(null)
    try {
      const eventId =
        preset === 'duplicate' ? lastEventId : `weather-${preset}-${Date.now()}`
      const rainfallMillimetres =
        preset === 'duplicate'
          ? PRESET_VALUES['threshold-met'].rainfallMillimetres
          : PRESET_VALUES[preset].rainfallMillimetres
      const observedAt =
        preset === 'duplicate'
          ? observedAtForPreset('threshold-met')
          : observedAtForPreset(preset)
      const presetBody = {
        rainfallMillimetres,
        observedAt,
        label:
          preset === 'duplicate'
            ? PRESET_VALUES['threshold-met'].label
            : PRESET_VALUES[preset].label,
      }
      const result = await submitObservation(
        policyId,
        {
          eventId,
          observedAt: presetBody.observedAt,
          rainfallMillimetres: presetBody.rainfallMillimetres,
          sourceHash: `sha256:${eventId}`,
        },
        idempotencyKeyForIntent(
          `observation:${policyId}:${eventId}:${
            preset === 'duplicate' ? 'duplicate-attempt' : 'initial'
          }`,
          {
          policyId,
          eventId,
          ...presetBody,
          },
        ),
      )
      setLastEventId(eventId)
      setSubmittedObservation({
        rainfallMillimetres: presetBody.rainfallMillimetres,
        observedAt: presetBody.observedAt,
        outcome: result.decisionReason,
      })
      savePolicyObservation(policyId, {
        rainfallMillimetres: presetBody.rainfallMillimetres,
        observedAt: presetBody.observedAt,
        outcome: result.decisionReason ?? '',
      })
      setMessage(
        `Observation ${result.operationState}: ${statusLabel(result.decisionReason, 'operations')}`,
      )
      await reload()
    } catch (caught) {
      setError(
        caught instanceof ApiClientError
          ? caught.ui.message
          : 'Observation could not be submitted.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  async function onPauseResume(paused: boolean) {
    setSubmitting(true)
    setError(null)
    try {
      const next = paused
        ? await pauseAutomation(policyId, pauseReason)
        : await resumeAutomation(policyId, pauseReason)
      setAutomation(next)
      setMessage(paused ? 'Automation paused and audited.' : 'Automation resumed.')
    } catch (caught) {
      setError(
        caught instanceof ApiClientError
          ? caught.ui.message
          : 'Automation change failed.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  async function onPayout() {
    if (!state) return
    setSubmitting(true)
    setError(null)
    try {
      const result = await initiatePayout(
        policyId,
        idempotencyKeyForIntent(`payout:${policyId}:${state.payoutStatus ?? 'initial'}`, {
          policyId,
          payoutStatus: state.payoutStatus,
        }),
      )
      setMessage(`Payout ${result.providerStatus}`)
      await reload()
    } catch (caught) {
      setError(
        caught instanceof ApiClientError
          ? caught.ui.message
          : 'Payout could not be initiated.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  function onPauseForm(event: FormEvent) {
    event.preventDefault()
    void onPauseResume(!automation?.paused)
  }

  if (loading) return <LoadingRegion label="Loading policy operations" />
  if (!state) {
    return (
      <div className="page">
        <PageHeader title="Policy unavailable" description={error ?? undefined} />
      </div>
    )
  }

  const canPayout = persona.role === 'payout-operator' || persona.role === 'platform-admin'
  const triggerThreshold =
    products.find((product) => product.productVersion === state.productVersion)
      ?.triggerThreshold ?? 50

  return (
    <div className="page page--operations page--policy-ops">
      <PageHeader
        title={`Policy ${policyId.slice(0, 8).toUpperCase()}`}
        actions={<StatusPill code={state.claimStatus ?? state.policyStatus} audience="operations" />}
      />
      <DefinitionList
        className="summary-grid ops-policy-summary"
        items={[
          { term: 'Policy status', detail: statusLabel(state.policyStatus, 'operations') },
          { term: 'Claim status', detail: statusLabel(state.claimStatus ?? state.reasonCode, 'operations') },
          { term: 'Reason', detail: statusLabel(state.reasonCode, 'operations') },
          {
            term: 'Automation',
            detail: automation?.paused ? 'Paused' : 'Active',
          },
        ]}
      />
      {submittedObservation ? (
        <RainfallGauge
          audience="operations"
          thresholdMillimetres={triggerThreshold}
          observedMillimetres={submittedObservation.rainfallMillimetres}
          observedAt={submittedObservation.observedAt}
          outcomeLabel={statusLabel(submittedObservation.outcome, 'operations')}
        />
      ) : observation ? (
        <RainfallGauge
          audience="operations"
          thresholdMillimetres={triggerThreshold}
          outcomeLabel={statusLabel(state.reasonCode, 'operations')}
        />
      ) : (
        <RainfallGauge audience="operations" thresholdMillimetres={triggerThreshold} />
      )}
      <section className="ops-section stack">
        <h2>Weather simulation</h2>
        <p>Submit a normalized observation using demo presets.</p>
        <div className="action-row">
          <Button disabled={submitting || automation?.paused} onClick={() => submitPreset('threshold-met')}>
            {PRESET_VALUES['threshold-met'].label}
          </Button>
          <Button disabled={submitting || automation?.paused} onClick={() => submitPreset('below-threshold')}>
            {PRESET_VALUES['below-threshold'].label}
          </Button>
          <Button disabled={submitting || automation?.paused} onClick={() => submitPreset('outside-window')}>
            {PRESET_VALUES['outside-window'].label}
          </Button>
          <Button disabled={submitting || automation?.paused} onClick={() => submitPreset('duplicate')}>
            Duplicate event
          </Button>
        </div>
        {automation?.paused ? (
          <p className="status-message status-message--warning" role="status">
            Observations are blocked while automation is paused.
          </p>
        ) : null}
      </section>
      <section className="ops-section stack">
        <h2>Automation control</h2>
        <form className="stack" onSubmit={onPauseForm}>
          <label className="field">
            <span>Reason hash</span>
            <input
              className="field__control"
              value={pauseReason}
              onChange={(event) => setPauseReason(event.target.value)}
            />
          </label>
          <Button type="submit" pending={submitting}>
            {automation?.paused ? 'Resume automation' : 'Pause automation'}
          </Button>
        </form>
      </section>
      {canPayout && state.payoutStatus !== 'CLAIM_SETTLED' ? (
        <section className="ops-section stack payout-panel">
          <h2>Payout</h2>
          <Button pending={submitting} onClick={onPayout}>
            {state.payoutStatus === 'PAYOUT_FAILED' ? 'Retry payout' : 'Initiate payout'}
          </Button>
        </section>
      ) : null}
      {canPayout && state.payoutStatus === 'CLAIM_SETTLED' ? (
        <section className="ops-section stack payout-panel">
          <h2>Payout</h2>
          <p className="status-message status-message--success" role="status">
            Claim already settled.
          </p>
        </section>
      ) : null}
      {timeline ? (
        <section className="ops-section timeline-section" aria-labelledby="ops-timeline-heading">
          <h2 id="ops-timeline-heading">Governed timeline</h2>
          <Timeline entries={timeline.entries} audience="operations" />
        </section>
      ) : null}
      {notifications && notifications.notifications.length > 0 ? (
        <section className="ops-section stack notifications-panel">
          <h2>Notifications</h2>
          <ul className="notification-list">
            {notifications.notifications.map((item) => (
              <li key={item.notificationId}>{item.message}</li>
            ))}
          </ul>
        </section>
      ) : null}
      <Link className="text-link" to={`/operations/audit/${policyId}`}>
        View audit export
      </Link>
      {message ? (
        <p className="status-message status-message--success" role="status">
          {message}
        </p>
      ) : null}
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
    </div>
  )
}
