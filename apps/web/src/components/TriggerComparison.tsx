import { formatDate } from '../content/format'

type TriggerComparisonProps = {
  thresholdMillimetres: number
  observedMillimetres: number
  observedAt?: string
  outcomeLabel?: string
}

export function TriggerComparison({
  thresholdMillimetres,
  observedMillimetres,
  observedAt,
  outcomeLabel,
}: TriggerComparisonProps) {
  const met = observedMillimetres >= thresholdMillimetres
  return (
    <section className="trigger-comparison" aria-labelledby="trigger-comparison-heading">
      <h2 id="trigger-comparison-heading">Rainfall trigger comparison</h2>
      <dl className="trigger-comparison__grid">
        <div>
          <dt>Trigger</dt>
          <dd>
            <span className="trigger-comparison__value">{thresholdMillimetres} mm</span>
          </dd>
        </div>
        <div>
          <dt>Observed</dt>
          <dd>
            <span
              className={`trigger-comparison__value trigger-comparison__value--${
                met ? 'met' : 'not-met'
              }`}
            >
              {observedMillimetres} mm
            </span>
          </dd>
        </div>
      </dl>
      {observedAt ? (
        <p className="trigger-comparison__meta">
          Observed on <time dateTime={observedAt}>{formatDate(observedAt)}</time>
        </p>
      ) : null}
      {outcomeLabel ? (
        <p className="trigger-comparison__outcome">{outcomeLabel}</p>
      ) : null}
    </section>
  )
}
