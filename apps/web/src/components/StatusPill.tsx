import { statusLabel, statusTone } from '../content/status-labels'

type StatusPillProps = {
  code: string | null | undefined
  audience?: 'customer' | 'operations'
}

export function StatusPill({ code, audience = 'customer' }: StatusPillProps) {
  const tone = statusTone(code)
  const label = statusLabel(code, audience)
  return (
    <span className={`status-pill status-pill--${tone}`}>
      <span className="status-pill__label">{label}</span>
    </span>
  )
}
