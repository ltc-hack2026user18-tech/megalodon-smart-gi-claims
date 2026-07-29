import { useEffect, useRef, useState } from 'react'
import { formatDateTime } from '../content/format'

type RainfallGaugeProps = {
  thresholdMillimetres: number
  observedMillimetres?: number | null
  observedAt?: string | null
  outcomeLabel?: string
  unit?: string
  audience?: 'customer' | 'operations'
}

function scaleMaximum(threshold: number, observed: number | null): number {
  const candidates = [threshold * 1.6, threshold + 20]
  if (observed !== null) {
    candidates.push(observed * 1.15)
  }
  return Math.max(...candidates)
}

/**
 * Shows measured rainfall against the immutable policy trigger.
 *
 * The observed value is rendered only when it is genuinely known. When no
 * observation has been evaluated yet the gauge shows the trigger and an
 * explicit waiting state rather than inventing a reading.
 */
export function RainfallGauge({
  thresholdMillimetres,
  observedMillimetres = null,
  observedAt = null,
  outcomeLabel,
  unit = 'mm',
  audience = 'customer',
}: RainfallGaugeProps) {
  const observed =
    typeof observedMillimetres === 'number' && Number.isFinite(observedMillimetres)
      ? observedMillimetres
      : null
  const maximum = scaleMaximum(thresholdMillimetres, observed)
  const triggerPercent = Math.min(100, (thresholdMillimetres / maximum) * 100)
  const targetPercent = observed === null ? 0 : Math.min(100, (observed / maximum) * 100)
  const met = observed !== null && observed >= thresholdMillimetres

  const [fillPercent, setFillPercent] = useState(0)
  const hasAnimated = useRef(false)

  useEffect(() => {
    if (observed === null) {
      setFillPercent(0)
      return
    }
    if (hasAnimated.current) {
      setFillPercent(targetPercent)
      return
    }
    hasAnimated.current = true
    const frame = window.requestAnimationFrame(() => setFillPercent(targetPercent))
    return () => window.cancelAnimationFrame(frame)
  }, [observed, targetPercent])

  const state = observed === null ? 'waiting' : met ? 'met' : 'not-met'
  const summary =
    observed === null
      ? `Cover pays when rainfall reaches ${thresholdMillimetres} ${unit} in a day. No qualifying reading yet.`
      : met
        ? `Rainfall reached ${observed} ${unit}, at or above the ${thresholdMillimetres} ${unit} trigger.`
        : `Rainfall reached ${observed} ${unit}, below the ${thresholdMillimetres} ${unit} trigger.`

  return (
    <section
      className={`rainfall-gauge rainfall-gauge--${state}`}
      aria-labelledby="rainfall-gauge-heading"
    >
      <div className="rainfall-gauge__header">
        <p className="section-eyebrow">
          {audience === 'customer' ? 'Your cover trigger' : 'Governed trigger evaluation'}
        </p>
        <h2 id="rainfall-gauge-heading">
          {observed === null
            ? `Pays at ${thresholdMillimetres} ${unit}`
            : `${observed} ${unit} recorded`}
        </h2>
      </div>

      <div className="rainfall-gauge__readouts">
        <div className="rainfall-gauge__readout">
          <span className="rainfall-gauge__readout-label">Trigger</span>
          <span className="rainfall-gauge__readout-value">
            {thresholdMillimetres}
            <abbr title="millimetres of rainfall">{unit}</abbr>
          </span>
        </div>
        <div className="rainfall-gauge__readout rainfall-gauge__readout--observed">
          <span className="rainfall-gauge__readout-label">Measured</span>
          <span className="rainfall-gauge__readout-value">
            {observed === null ? (
              <span className="rainfall-gauge__pending-value">–</span>
            ) : (
              <>
                {observed}
                <abbr title="millimetres of rainfall">{unit}</abbr>
              </>
            )}
          </span>
        </div>
      </div>

      <div className="rainfall-gauge__track" aria-hidden="true">
        <div className="rainfall-gauge__fill" style={{ width: `${fillPercent}%` }} />
        <div className="rainfall-gauge__trigger" style={{ left: `${triggerPercent}%` }}>
          <span className="rainfall-gauge__trigger-flag">{thresholdMillimetres}{unit}</span>
        </div>
      </div>
      <div className="rainfall-gauge__scale" aria-hidden="true">
        <span>0{unit}</span>
        <span>{Math.round(maximum)}{unit}</span>
      </div>

      <p className="rainfall-gauge__summary">{summary}</p>

      {outcomeLabel ? (
        <p className="rainfall-gauge__outcome">{outcomeLabel}</p>
      ) : null}
      {observedAt ? (
        <p className="rainfall-gauge__meta">
          Verified observation recorded{' '}
          <time dateTime={observedAt}>{formatDateTime(observedAt)}</time>
        </p>
      ) : null}
      <p className="rainfall-gauge__basis fine-print">
        Payment follows the recorded rainfall reading, so your actual loss may differ.
      </p>
    </section>
  )
}
