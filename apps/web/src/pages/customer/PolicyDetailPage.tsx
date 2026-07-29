import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import {
  downloadPolicyDocument,
  getPolicyNotifications,
  getPolicyState,
  getPolicyTimeline,
  listProducts,
} from '../../api/services'
import type {
  PolicyNotifications,
  PolicyState,
  PolicyTimeline,
  Product,
} from '../../api/types'
import {
  getPolicyCoverWindow,
  getPolicyObservation,
  getPolicyholderName,
} from '../../api/session-store'
import { formatDate, formatDateTime, formatMinorUnits } from '../../content/format'
import { statusLabel } from '../../content/status-labels'
import { Button } from '../../components/Button'
import {
  DefinitionList,
  IntegrityStrip,
  LoadingRegion,
} from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { RainfallGauge } from '../../components/RainfallGauge'
import { StatusPill } from '../../components/StatusPill'
import { Timeline } from '../../components/Timeline'
import { usePageTitle } from '../../hooks/usePageTitle'

export function PolicyDetailPage() {
  const { policyId = '' } = useParams()
  const policyholderName = useMemo(() => getPolicyholderName(policyId), [policyId])
  const coverWindow = useMemo(() => getPolicyCoverWindow(policyId), [policyId])
  const observation = useMemo(() => getPolicyObservation(policyId), [policyId])
  const [state, setState] = useState<PolicyState | null>(null)
  const [timeline, setTimeline] = useState<PolicyTimeline | null>(null)
  const [notifications, setNotifications] = useState<PolicyNotifications | null>(null)
  const [products, setProducts] = useState<Product[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [downloading, setDownloading] = useState(false)

  useEffect(() => {
    let active = true
    listProducts()
      .then((available) => {
        if (active) setProducts(available)
      })
      .catch(() => {
        /* cover terms still render from the policy record */
      })
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    async function load() {
      try {
        const [policyState, policyTimeline, policyNotifications] = await Promise.all([
          getPolicyState(policyId),
          getPolicyTimeline(policyId),
          getPolicyNotifications(policyId),
        ])
        if (!controller.signal.aborted) {
          setState(policyState)
          setTimeline(policyTimeline)
          setNotifications(policyNotifications)
        }
      } catch (caught) {
        if (!controller.signal.aborted) {
          setError(
            caught instanceof ApiClientError
              ? caught.ui.message
              : 'Unable to load this policy.',
          )
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      }
    }
    void load()
    return () => controller.abort()
  }, [policyId])

  usePageTitle(state ? `Policy ${policyId.slice(0, 8)}` : 'Policy')

  async function onDownload() {
    setDownloading(true)
    try {
      const blob = await downloadPolicyDocument(policyId)
      const url = URL.createObjectURL(blob)
      const anchor = document.createElement('a')
      anchor.href = url
      anchor.download = `policy-${policyId}.pdf`
      anchor.click()
      URL.revokeObjectURL(url)
    } catch {
      setError('Policy document could not be downloaded.')
    } finally {
      setDownloading(false)
    }
  }

  if (loading) return <LoadingRegion label="Loading policy" />
  if (error || !state) {
    return (
      <div className="page">
        <PageHeader title="Policy unavailable" description={error ?? undefined} />
      </div>
    )
  }

  const showReviewLink =
    state.claimStatus === 'CLAIM_DENIED' || state.reasonCode === 'THRESHOLD_NOT_MET'
  const triggerThreshold =
    products.find((product) => product.productVersion === state.productVersion)
      ?.triggerThreshold ?? null
  const observationRecorded = timeline?.entries.some(
    (entry) => entry.action === 'SUBMIT_OBSERVATION',
  )

  return (
    <div className="page page--policy">
      <PageHeader
        title={`Policy ${policyId.slice(0, 8).toUpperCase()}`}
        actions={<StatusPill code={state.claimStatus ?? state.policyStatus} />}
      />
      <IntegrityStrip>Your policy record is active and protected</IntegrityStrip>
      <DefinitionList
        className="summary-grid policy-summary"
        items={[
          ...(policyholderName ? [{ term: 'Policyholder', detail: policyholderName }] : []),
          { term: 'Benefit', detail: formatMinorUnits(state.payoutAmountMinorUnits) },
          { term: 'Product', detail: state.productVersion },
          ...(coverWindow
            ? [{ term: 'Cover ends', detail: formatDate(coverWindow.endsAt) }]
            : []),
          { term: 'Status', detail: statusLabel(state.policyStatus, 'customer') },
          {
            term: 'Claim',
            detail: statusLabel(state.claimStatus ?? state.reasonCode, 'customer'),
          },
        ]}
      />
      <div className="action-row">
        <Button pending={downloading} pendingLabel="Downloading…" onClick={onDownload}>
          Download policy document
        </Button>
      </div>
      {triggerThreshold !== null ? (
        <RainfallGauge
          thresholdMillimetres={triggerThreshold}
          observedMillimetres={observationRecorded ? observation?.rainfallMillimetres : null}
          observedAt={observationRecorded ? observation?.observedAt : null}
          outcomeLabel={
            observationRecorded ? statusLabel(state.reasonCode, 'customer') : undefined
          }
        />
      ) : null}
      {observationRecorded && triggerThreshold === null ? (
        <section className="outcome-panel" aria-labelledby="weather-outcome-title">
          <p className="section-eyebrow">Weather decision</p>
          <h2 id="weather-outcome-title">
            {statusLabel(state.reasonCode, 'customer')}
          </h2>
          <p>
            The verified observation was evaluated against the rule in your policy.
            The exact recorded outcome is shown in the timeline below.
          </p>
        </section>
      ) : null}
      {timeline ? (
        <section className="timeline-section" aria-labelledby="policy-timeline-heading">
          <div>
            <p className="section-eyebrow">One source of truth</p>
            <h2 id="policy-timeline-heading">Policy timeline</h2>
          </div>
          <Timeline entries={timeline.entries} audience="customer" />
        </section>
      ) : null}
      {notifications && notifications.notifications.length > 0 ? (
        <section className="notifications-panel stack">
          <h2>Notifications</h2>
          <ul className="notification-list">
            {notifications.notifications.map((item) => (
              <li key={item.notificationId}>
                <p>{item.message}</p>
                <p className="fine-print">
                  {item.channels.join(', ')} · {formatDateTime(item.occurredAt)}
                </p>
              </li>
            ))}
          </ul>
        </section>
      ) : null}
      {showReviewLink ? (
        <Link className="text-link" to={`/customer/policies/${policyId}/review`}>
          Request a review
        </Link>
      ) : null}
    </div>
  )
}
