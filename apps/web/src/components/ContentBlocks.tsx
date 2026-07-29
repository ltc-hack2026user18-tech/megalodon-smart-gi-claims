import type { ReactNode } from 'react'

export function LoadingRegion({ label = 'Loading' }: { label?: string }) {
  return (
    <div className="loading-region" role="status" aria-live="polite">
      <p>{label}…</p>
    </div>
  )
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string
  description: string
  action?: ReactNode
}) {
  return (
    <section className="empty-state">
      <h2>{title}</h2>
      <p>{description}</p>
      {action ? <div className="empty-state__action">{action}</div> : null}
    </section>
  )
}

export function IntegrityStrip({ children }: { children: ReactNode }) {
  return (
    <div className="integrity-strip" role="status">
      {children}
    </div>
  )
}

export function DefinitionList({
  items,
  className = '',
}: {
  items: Array<{ term: string; detail: ReactNode }>
  className?: string
}) {
  return (
    <dl className={`definition-list ${className}`.trim()}>
      {items.map((item) => (
        <div key={item.term}>
          <dt>{item.term}</dt>
          <dd>{item.detail}</dd>
        </div>
      ))}
    </dl>
  )
}
