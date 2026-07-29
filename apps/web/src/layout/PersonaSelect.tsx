import { useId } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useActor } from '../auth/actor-context'
import { nextPathAfterPersonaChange } from '../auth/demo-workspace'

export function PersonaSelect() {
  const { personasEnabled, persona, personas, setPersonaId } = useActor()
  const navigate = useNavigate()
  const location = useLocation()
  const selectId = useId()
  const hintId = useId()

  if (!personasEnabled) {
    return null
  }

  return (
    <div className="persona-select">
      <label htmlFor={selectId}>Demo identity</label>
      <select
        id={selectId}
        data-testid="demo-identity"
        value={persona.id}
        aria-describedby={hintId}
        onChange={async (event) => {
          const nextId = event.target.value
          const nextPersona = personas.find((item) => item.id === nextId)
          if (!nextPersona) {
            return
          }
          const nextPath = nextPathAfterPersonaChange(
            location.pathname,
            nextPersona,
            location.search,
          )
          await setPersonaId(nextId)
          if (nextPath) {
            void navigate(nextPath, { replace: true })
          }
        }}
      >
        {personas.map((item) => (
          <option key={item.id} value={item.id}>
            {item.label}
          </option>
        ))}
      </select>
      <p id={hintId} className="persona-select__hint">
        Each identity opens its home. Maker and checker stay on an open review so both can vote.
      </p>
    </div>
  )
}
