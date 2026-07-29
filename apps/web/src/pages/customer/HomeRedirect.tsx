import { useEffect, useState } from 'react'
import { Navigate } from 'react-router-dom'
import { listPolicies } from '../../api/services'
import { useActor } from '../../auth/actor-context'
import { isWorkforcePersona, workspaceHomeForPersona } from '../../auth/demo-workspace'
import { LoadingRegion } from '../../components/ContentBlocks'

export function HomeRedirect() {
  const { persona, personasEnabled } = useActor()
  const [target, setTarget] = useState<string | null>(null)

  useEffect(() => {
    if (personasEnabled && isWorkforcePersona(persona)) {
      setTarget(workspaceHomeForPersona(persona))
      return
    }

    const controller = new AbortController()
    async function load() {
      try {
        const page = await listPolicies()
        if (controller.signal.aborted) return
        setTarget(page.items.length > 0 ? '/customer/policies' : '/customer/quote')
      } catch {
        if (!controller.signal.aborted) {
          setTarget('/customer/quote')
        }
      }
    }
    void load()
    return () => controller.abort()
  }, [persona, personasEnabled])

  if (!target) {
    return <LoadingRegion label="Loading your cover" />
  }

  return <Navigate to={target} replace />
}
