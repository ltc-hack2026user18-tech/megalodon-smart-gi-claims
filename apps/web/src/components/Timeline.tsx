import { statusLabel } from '../content/status-labels'
import { formatDateTime } from '../content/format'
import type { PolicyTimelineEntry } from '../api/types'

type TimelineProps = {
  entries: PolicyTimelineEntry[]
  audience?: 'customer' | 'operations'
}

export function Timeline({ entries, audience = 'customer' }: TimelineProps) {
  if (entries.length === 0) {
    return <p className="timeline__empty">No events yet.</p>
  }

  const sorted = [...entries].sort(
    (a, b) => new Date(a.occurredAt).getTime() - new Date(b.occurredAt).getTime(),
  )

  return (
    <ol className="timeline">
      {sorted.map((entry, index) => {
        const isCurrent = index === sorted.length - 1
        return (
          <li
            key={entry.entryId}
            className="timeline__item"
            aria-current={isCurrent ? 'step' : undefined}
          >
            <div className="timeline__marker" aria-hidden="true" />
            <div className="timeline__content">
              <p className="timeline__title">
                {formatAction(entry.action)} —{' '}
                {statusLabel(entry.status, audience)}
              </p>
              <p className="timeline__time">
                <time dateTime={entry.occurredAt}>{formatDateTime(entry.occurredAt)}</time>
              </p>
              {entry.reasonCode ? (
                <p className="timeline__detail">
                  {statusLabel(entry.reasonCode, audience)}
                </p>
              ) : null}
              {audience === 'operations' && entry.ledgerOperationRef ? (
                <p className="timeline__meta">Ref: {entry.ledgerOperationRef}</p>
              ) : null}
            </div>
          </li>
        )
      })}
    </ol>
  )
}

function formatAction(action: string): string {
  return action
    .replaceAll('_', ' ')
    .toLowerCase()
    .replace(/^\w/, (c) => c.toUpperCase())
}
