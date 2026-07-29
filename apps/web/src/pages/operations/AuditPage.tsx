import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import { getAuditEvents, getPolicyIntegrity } from '../../api/services'
import type { PolicyAudit, PolicyIntegrity } from '../../api/types'
import { formatDateTime } from '../../content/format'
import { LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { TokenisationFlow } from '../../components/TokenisationFlow'
import { usePageTitle } from '../../hooks/usePageTitle'

export function AuditPage() {
  const { policyId = '' } = useParams()
  const [audit, setAudit] = useState<PolicyAudit | null>(null)
  const [integrity, setIntegrity] = useState<PolicyIntegrity | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  usePageTitle('Audit export')

  useEffect(() => {
    async function load() {
      try {
        const [events, evidence] = await Promise.all([
          getAuditEvents(policyId),
          getPolicyIntegrity(policyId),
        ])
        setAudit(events)
        setIntegrity(evidence)
      } catch (caught) {
        setError(
          caught instanceof ApiClientError
            ? caught.ui.message
            : 'Audit evidence could not be loaded.',
        )
      } finally {
        setLoading(false)
      }
    }
    void load()
  }, [policyId])

  if (loading) return <LoadingRegion label="Loading audit evidence" />

  return (
    <div className="page page--operations">
      <p className="section-eyebrow">Immutable evidence</p>
      <PageHeader
        title="Audit export"
        description={`Policy ${policyId.slice(0, 8).toUpperCase()}`}
      />
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
      {integrity ? (
        <section className="ops-section stack">
          <TokenisationFlow integrity={integrity} />
          {integrity.latestUpdateReference ? (
            <details>
              <summary>Latest ledger update reference</summary>
              <code className="technical-reference">
                {integrity.latestUpdateAction ?? 'LEDGER UPDATE'} ·{' '}
                {integrity.latestUpdateReference}
              </code>
            </details>
          ) : null}
        </section>
      ) : null}
      {audit ? (
        <ol className="audit-list">
          {audit.events.map((event) => (
            <li key={event.eventId} className="audit-list__item">
              <p>
                <strong>{event.action}</strong> · {event.outcome}
              </p>
              <p>
                {formatDateTime(event.occurredAt)} · {event.actorType}{' '}
                {event.actorId}
              </p>
              {event.reasonCode ? <p>{event.reasonCode}</p> : null}
              <details>
                <summary>Technical references</summary>
                <p>Correlation {event.correlationId}</p>
                <p>Request hash {event.requestHash}</p>
                {event.ledgerOperationRef ? <p>Ledger ref {event.ledgerOperationRef}</p> : null}
              </details>
            </li>
          ))}
        </ol>
      ) : null}
      <Link className="text-link" to={`/operations/policies/${policyId}`}>
        Back to policy operations
      </Link>
    </div>
  )
}
