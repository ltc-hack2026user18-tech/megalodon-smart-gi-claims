import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import { listWorkItems } from '../../api/services'
import type { OperationsWorkItem } from '../../api/types'
import { statusLabel } from '../../content/status-labels'
import { formatDateTime } from '../../content/format'
import { LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { StatusPill } from '../../components/StatusPill'
import { usePageTitle } from '../../hooks/usePageTitle'

export function WorkItemsPage() {
  usePageTitle('Work items')
  const [searchParams, setSearchParams] = useSearchParams()
  const [items, setItems] = useState<OperationsWorkItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const type = searchParams.get('type') ?? ''
  const status = searchParams.get('status') ?? ''

  useEffect(() => {
    async function load() {
      setLoading(true)
      try {
        const page = await listWorkItems({
          type: type || undefined,
          status: status || undefined,
        })
        setItems(page.items)
        setError(null)
      } catch (caught) {
        setError(
          caught instanceof ApiClientError
            ? caught.ui.message
            : 'Work items could not be loaded.',
        )
      } finally {
        setLoading(false)
      }
    }
    void load()
  }, [type, status])

  function updateFilter(key: string, value: string) {
    const next = new URLSearchParams(searchParams)
    if (value) next.set(key, value)
    else next.delete(key)
    setSearchParams(next)
  }

  return (
    <div className="page page--operations">
      <PageHeader
        title="Work items"
        description="Prioritize review, payout recovery, paused automation, and pending ledger work."
      />
      <form className="filter-bar filter-panel" onSubmit={(event) => event.preventDefault()}>
        <div className="field">
          <label htmlFor="type-filter">Item type</label>
          <select
            id="type-filter"
            className="field__control"
            value={type}
            onChange={(event) => updateFilter('type', event.target.value)}
          >
            <option value="">All types</option>
            <option value="REVIEW">Review</option>
            <option value="PAYOUT_RETRY">Payout retry</option>
            <option value="AUTOMATION_PAUSED">Automation paused</option>
            <option value="PENDING_OPERATION">Pending operation</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="status-filter">Status</label>
          <select
            id="status-filter"
            className="field__control"
            value={status}
            onChange={(event) => updateFilter('status', event.target.value)}
          >
            <option value="">All statuses</option>
            <option value="PENDING">Pending</option>
            <option value="FAILED">Failed</option>
            <option value="PAUSED">Paused</option>
            <option value="REJECTED">Rejected</option>
          </select>
        </div>
      </form>
      {loading ? <LoadingRegion label="Loading work items" /> : null}
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
      {!loading && items.length === 0 ? (
        <section className="empty-state empty-state--wide" role="status">
          <h2>{type === 'REVIEW' ? 'No open reviews' : 'No matching work'}</h2>
          <p>
            {type === 'REVIEW'
              ? 'Reviews appear here after a customer requests a review on a denied claim. Run the below-threshold path, then open Reviews again.'
              : 'Try another filter, or return to the overview. No action is required for this view.'}
          </p>
        </section>
      ) : null}
      {items.length > 0 ? (
        <>
          <div className="data-table-wrap">
            <table className="data-table">
              <caption className="sr-only">Operational work queue</caption>
              <thead>
                <tr>
                  <th scope="col">Reference</th>
                  <th scope="col">Type</th>
                  <th scope="col">State</th>
                  <th scope="col">Automation</th>
                  <th scope="col">Updated</th>
                  <th scope="col">Action</th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <tr key={`${item.policyId}-${item.workItemType}`}>
                    <td>{item.policyId.slice(0, 8).toUpperCase()}</td>
                    <td>{item.workItemType}</td>
                    <td>
                      <StatusPill
                        code={item.reviewState ?? item.payoutState ?? item.state}
                        audience="operations"
                      />
                    </td>
                    <td>{item.automationPaused ? 'Paused' : 'Active'}</td>
                    <td>{formatDateTime(item.updatedAt)}</td>
                    <td>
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
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <ul className="record-list record-list--mobile">
            {items.map((item) => (
              <li key={`mobile-${item.policyId}-${item.workItemType}`}>
                <p>
                  <strong>{item.policyId.slice(0, 8).toUpperCase()}</strong> ·{' '}
                  {item.workItemType}
                </p>
                <p>{statusLabel(item.state, 'operations')}</p>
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
        </>
      ) : null}
    </div>
  )
}
