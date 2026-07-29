import { render, type RenderOptions } from '@testing-library/react'
import type { ReactElement, ReactNode } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { ActorProvider } from '../auth/actor-context'

function Providers({ children }: { children: ReactNode }) {
  return (
    <ActorProvider>
      <MemoryRouter>{children}</MemoryRouter>
    </ActorProvider>
  )
}

export function renderWithProviders(
  ui: ReactElement,
  options?: Omit<RenderOptions, 'wrapper'>,
) {
  return render(ui, { wrapper: Providers, ...options })
}
