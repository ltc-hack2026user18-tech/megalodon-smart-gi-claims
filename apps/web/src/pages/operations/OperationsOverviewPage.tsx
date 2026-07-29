import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import { getOperationsMetrics, getPlatformStatus, listWorkItems } from '../../api/services'
import type { OperationsMetrics, OperationsWorkItem, PlatformStatus } from '../../api/types'
import { formatDateTime } from '../../content/format'
import { LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { usePageTitle } from '../../hooks/usePageTitle'

export function OperationsOverviewPage() {
  usePageTitle('Operations overview')
  const [platform, setPlatform] = useState<PlatformStatus | null>(null)
  const [metrics, setMetrics] = useState<OperationsMetrics | null>(null)
  const [workItems, setWorkItems] = useState<OperationsWorkItem[]>([])
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    async function load() {
      const results = await Promise.allSettled([
        getPlatformStatus(),
        getOperationsMetrics(),
        listWorkItems({ limit: 5 }),
      ])
      const [platformResult, metricsResult, workItemsResult] = results
      if (platformResult.status === 'fulfilled') {
        setPlatform(platformResult.value)
      }
      if (metricsResult.status === 'fulfilled') {
        setMetrics(metricsResult.value)
      }
      if (workItemsResult.status === 'fulfilled') {
        setWorkItems(workItemsResult.value.items)
      }
      const firstFailure = results.find((result) => result.status === 'rejected')
      if (firstFailure && firstFailure.status === 'rejected') {
        const reason = firstFailure.reason
        setError(
          reason instanceof ApiClientError
            ? reason.ui.message
            : 'Some operations data could not be loaded.',
        )
      } else {
        setError(null)
      }
      setLoading(false)
    }
    void load()
  }, [])

  if (loading) return <LoadingRegion label="Loading operations overview" />

  return (
    <div className="page page--operations">
      <header className="ops-page-header">
        <div>
          <p className="section-eyebrow">Smart GI Claims</p>
          <PageHeader
            title="Operations overview"
            description="Claims, reviews, payouts, and platform evidence in one controlled workspace."
          />
        </div>
        <Link className="btn btn--primary" to="/operations/work-items">
          Open work queue
        </Link>
      </header>
      {platform ? (
        <section className="health-strip" aria-label="Platform health">
          <span className="health-strip__indicator" aria-hidden="true" />
          <div>
            <strong>Platform available</strong>
            <span>
              {platform.service} · checked {formatDateTime(platform.checkedAt)}
            </span>
          </div>
          <span className="health-strip__environment">Local · Mock ledger</span>
        </section>
      ) : null}
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
      {metrics ? (
        <section className="ops-section" aria-labelledby="operations-performance">
          <div className="section-heading-row">
            <div>
              <p className="section-eyebrow">Current evidence</p>
              <h2 id="operations-performance">Operational performance</h2>
            </div>
            <p className="fine-print">
              Measured {formatDateTime(metrics.measuredAt)}
            </p>
          </div>
          <div className="kpi-band">
          <dl>
            <div>
              <dt>Active policies</dt>
              <dd>{metrics.policies}</dd>
            </div>
            <div>
              <dt>Straight-through rate</dt>
              <dd>{(metrics.straightThroughRateBasisPoints / 100).toFixed(1)}%</dd>
            </div>
            <div>
              <dt>Pending operations</dt>
              <dd>{metrics.pendingOperations}</dd>
            </div>
            <div>
              <dt>Open reviews</dt>
              <dd>{metrics.reviewRequests}</dd>
            </div>
            <div>
              <dt>Duplicate rejections</dt>
              <dd>{metrics.duplicateRejections}</dd>
            </div>
            <div>
              <dt>Payout success / failure</dt>
              <dd>
                {metrics.successfulPayouts} / {metrics.failedPayouts}
              </dd>
            </div>
            <div>
              <dt>Observation → decision</dt>
              <dd>{metrics.observationToDecisionAverageMilliseconds} ms</dd>
            </div>
            <div>
              <dt>Decision → settlement</dt>
              <dd>{metrics.decisionToSettlementAverageMilliseconds} ms</dd>
            </div>
            <div>
              <dt>Straight-through eligible</dt>
              <dd>
                {metrics.straightThroughEligibleClaims} / {metrics.uniqueObservationClaims}
              </dd>
            </div>
          </dl>
          </div>
          <div className="outcome-summary">
            <div>
              <h3>Automatic claim outcomes</h3>
              <p>
                <strong>{metrics.authorizedClaims}</strong> threshold met ·{' '}
                <strong>{metrics.deniedClaims}</strong> denied (review approvals are
                excluded from straight-through)
              </p>
            </div>
            <div className="outcome-summary__track" aria-hidden="true">
              <span
                className="outcome-summary__authorized"
                style={{
                  width: `${Math.max(
                    0,
                    metrics.authorizedClaims + metrics.deniedClaims === 0
                      ? 0
                      : (metrics.authorizedClaims /
                          (metrics.authorizedClaims + metrics.deniedClaims)) *
                          100,
                  )}%`,
                }}
              />
            </div>
          </div>
        </section>
      ) : null}
      <section className="ops-section" aria-labelledby="attention-heading">
        <div className="section-heading-row">
          <div>
            <p className="section-eyebrow">Action required</p>
            <h2 id="attention-heading">Work needing attention</h2>
          </div>
          <div className="action-row">
            <Link className="text-link" to="/operations/work-items?type=REVIEW">
              View review queue
            </Link>
            <Link className="text-link" to="/operations/work-items">
              View all work items
            </Link>
          </div>
        </div>
        {workItems.length === 0 ? (
          <div className="empty-state empty-state--compact">
            <h3>No open work</h3>
            <p>
              There are no review, payout, paused automation, or pending items. Open
              Reviews after a customer requests a review on a denied claim.
            </p>
          </div>
        ) : (
          <ul className="attention-list">
            {workItems.map((item) => (
              <li key={`${item.policyId}-${item.workItemType}`}>
                <div>
                  <p className="attention-list__type">{item.workItemType.replaceAll('_', ' ')}</p>
                  <p>
                    Policy {item.policyId.slice(0, 8).toUpperCase()} · {item.state}
                  </p>
                </div>
                <Link
                  className="text-link"
                  to={
                    item.workItemType === 'REVIEW' && item.reviewId
                      ? `/operations/reviews/${item.reviewId}?policyId=${item.policyId}`
                      : `/operations/policies/${item.policyId}`
                  }
                >
                  {item.workItemType === 'REVIEW' ? 'Open review' : 'Open policy'}
                </Link>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
