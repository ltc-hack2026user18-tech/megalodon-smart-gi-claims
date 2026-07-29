import {
  createContext,
  useCallback,
  useContext,
  useLayoutEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { setActorRefProvider } from '../api/client'
import {
  DEMO_AUTH_ENABLED,
  getDemoPersonaId,
  switchDemoPersona,
} from './demo-session'
import {
  DEFAULT_PERSONA,
  DEVELOPMENT_PERSONAS,
  type DevelopmentPersona,
} from './development-personas'

const DEV_PERSONAS_ENABLED =
  import.meta.env.DEV || import.meta.env.VITE_DEV_PERSONAS === 'true'

// Either mode lets a user act as a persona. Header mode is local only; token
// mode requires the server to sign each persona change.
const PERSONA_SWITCHING_ENABLED = DEV_PERSONAS_ENABLED || DEMO_AUTH_ENABLED

const PERSONA_STORAGE_KEY = 'smartgi.demoPersonaId'

function readStoredPersonaId(): string {
  if (!PERSONA_SWITCHING_ENABLED || typeof window === 'undefined') {
    return DEFAULT_PERSONA.id
  }
  if (DEMO_AUTH_ENABLED) {
    const signedIn = getDemoPersonaId()
    if (signedIn && DEVELOPMENT_PERSONAS.some((item) => item.id === signedIn)) {
      return signedIn
    }
  }
  try {
    const stored = window.sessionStorage.getItem(PERSONA_STORAGE_KEY)
    if (stored && DEVELOPMENT_PERSONAS.some((item) => item.id === stored)) {
      return stored
    }
  } catch {
    // Ignore storage access failures in restricted contexts.
  }
  return DEFAULT_PERSONA.id
}

type ActorContextValue = {
  personasEnabled: boolean
  persona: DevelopmentPersona
  personas: readonly DevelopmentPersona[]
  setPersonaId: (id: string) => Promise<void>
  actorRef: string | null
}

const ActorContext = createContext<ActorContextValue | null>(null)

export function ActorProvider({ children }: { children: ReactNode }) {
  const [personaId, setPersonaIdState] = useState(readStoredPersonaId)

  const persona =
    DEVELOPMENT_PERSONAS.find((item) => item.id === personaId) ?? DEFAULT_PERSONA

  const setPersonaId = useCallback(async (id: string) => {
    if (!DEVELOPMENT_PERSONAS.some((item) => item.id === id)) {
      return
    }
    // In token mode the server must issue a new session before the UI acts as
    // the new persona, otherwise the next request still carries the old roles.
    if (DEMO_AUTH_ENABLED) {
      const switched = await switchDemoPersona(id)
      if (!switched) {
        return
      }
    }
    setPersonaIdState(id)
    try {
      window.sessionStorage.setItem(PERSONA_STORAGE_KEY, id)
    } catch {
      // Ignore storage access failures in restricted contexts.
    }
  }, [])

  const actorRef = DEV_PERSONAS_ENABLED ? persona.actorRef : null

  // Layout effect so first-paint data fetches (child useEffect) see X-Actor-Ref.
  useLayoutEffect(() => {
    if (!DEV_PERSONAS_ENABLED) {
      setActorRefProvider(null)
      return
    }
    setActorRefProvider(() => actorRef)
    return () => setActorRefProvider(null)
  }, [actorRef])

  const value = useMemo<ActorContextValue>(
    () => ({
      personasEnabled: PERSONA_SWITCHING_ENABLED,
      persona,
      personas: DEVELOPMENT_PERSONAS,
      setPersonaId,
      actorRef,
    }),
    [persona, setPersonaId, actorRef],
  )

  return <ActorContext.Provider value={value}>{children}</ActorContext.Provider>
}

export function useActor(): ActorContextValue {
  const context = useContext(ActorContext)
  if (!context) {
    throw new Error('useActor must be used within ActorProvider')
  }
  return context
}
