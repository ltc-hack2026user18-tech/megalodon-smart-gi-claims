import { useEffect, useState } from 'react'
import { apiFetch } from '../api/client'
import { ApiClientError } from '../api/errors'
import { useActor } from '../auth/actor-context'
import { formatDateTime } from '../content/format'

type PlatformStatus = {
  service: string
  status: string
  checkedAt: string
}

type LoadState =
  | { kind: 'loading' }
  | { kind: 'ready'; data: PlatformStatus }
  | { kind: 'error'; message: string }

export function PlatformStatusPage() {
  const { personasEnabled, persona } = useActor()
  const [state, setState] = useState<LoadState>({ kind: 'loading' })

  useEffect(() => {
    const controller = new AbortController()

    async function load() {
      try {
        const data = await apiFetch<PlatformStatus>('/api/v1/platform', {
          signal: controller.signal,
        })
        setState({ kind: 'ready', data })
      } catch (error) {
        if (controller.signal.aborted) {
          return
        }
        const message =
          error instanceof ApiClientError
            ? error.ui.message
            : 'Unable to reach the platform API. Showing a local stub.'
        setState({
          kind: 'error',
          message,
        })
      }
    }

    void load()
    return () => controller.abort()
  }, [])

  return (
    <section className="status-panel" aria-labelledby="platform-status-heading">
      {personasEnabled ? (
        <p className="demo-identity">Demo identity: {persona.label}</p>
      ) : null}
      <h1 id="platform-status-heading">Platform status</h1>
      {state.kind === 'loading' ? <p>Checking platform availability…</p> : null}
      {state.kind === 'ready' ? (
        <dl>
          <div>
            <dt>Service</dt>
            <dd>{state.data.service}</dd>
          </div>
          <div>
            <dt>Status</dt>
            <dd>{state.data.status}</dd>
          </div>
          <div>
            <dt>Checked at</dt>
            <dd>{formatDateTime(state.data.checkedAt)}</dd>
          </div>
        </dl>
      ) : null}
      {state.kind === 'error' ? (
        <>
          <dl>
            <div>
              <dt>Service</dt>
              <dd>smart-gi-claims-api</dd>
            </div>
            <div>
              <dt>Status</dt>
              <dd>UNAVAILABLE (local stub)</dd>
            </div>
            <div>
              <dt>Checked at</dt>
              <dd>{formatDateTime(new Date().toISOString())}</dd>
            </div>
          </dl>
          <p className="status-error" role="status">
            {state.message}
          </p>
        </>
      ) : null}
    </section>
  )
}
