import { BrowserRouter } from 'react-router-dom'
import { ActorProvider } from '../auth/actor-context'
import { ErrorBoundary } from './error-boundary'
import { AppRoutes } from './routes'

export default function App() {
  return (
    <ErrorBoundary>
      <ActorProvider>
        <BrowserRouter>
          <div className="app-shell">
            <AppRoutes />
          </div>
        </BrowserRouter>
      </ActorProvider>
    </ErrorBoundary>
  )
}
