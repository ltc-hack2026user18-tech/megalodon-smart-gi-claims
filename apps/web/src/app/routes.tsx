import type { ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { RequireAudit, RequireReview, RequireWorkforce } from '../auth/route-guards'
import { DEMO_AUTH_ENABLED, getDemoToken } from '../auth/demo-session'
import { AppShell } from '../layout/AppShell'
import { HomeRedirect } from '../pages/customer/HomeRedirect'
import { OnboardingPage } from '../pages/customer/OnboardingPage'
import { PoliciesPage } from '../pages/customer/PoliciesPage'
import { PolicyDetailPage } from '../pages/customer/PolicyDetailPage'
import { PurchasePage } from '../pages/customer/PurchasePage'
import { QuotePage } from '../pages/customer/QuotePage'
import { QuoteResultPage } from '../pages/customer/QuoteResultPage'
import { ReviewRequestPage } from '../pages/customer/ReviewRequestPage'
import { AuditPage } from '../pages/operations/AuditPage'
import { OperationsOverviewPage } from '../pages/operations/OperationsOverviewPage'
import { PolicyOpsPage } from '../pages/operations/PolicyOpsPage'
import { ReviewDecisionPage } from '../pages/operations/ReviewDecisionPage'
import { WorkItemsPage } from '../pages/operations/WorkItemsPage'
import { SignInPage } from '../pages/system/SignInPage'
import {
  NotAuthorizedPage,
  ServiceUnavailablePage,
} from '../pages/system/SystemPages'

/**
 * On publicly reachable deployments every application route requires a signed
 * session. Locally this is a pass-through so persona switching stays instant.
 */
function RequireDemoSession({ children }: { children: ReactNode }) {
  if (DEMO_AUTH_ENABLED && !getDemoToken()) {
    return <Navigate to="/sign-in" replace />
  }
  return <>{children}</>
}

function CustomerLayout({ children }: { children: ReactNode }) {
  return (
    <RequireDemoSession>
      <AppShell mode="customer">{children}</AppShell>
    </RequireDemoSession>
  )
}

function OperationsLayout({ children }: { children: ReactNode }) {
  return (
    <RequireDemoSession>
      <RequireWorkforce>
        <AppShell mode="operations">{children}</AppShell>
      </RequireWorkforce>
    </RequireDemoSession>
  )
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/sign-in" element={<SignInPage />} />

      <Route
        path="/customer/quote"
        element={
          <CustomerLayout>
            <QuotePage />
          </CustomerLayout>
        }
      />
      <Route
        path="/customer/quote/:quoteId"
        element={
          <CustomerLayout>
            <QuoteResultPage />
          </CustomerLayout>
        }
      />
      <Route
        path="/customer/onboarding/:quoteId"
        element={
          <CustomerLayout>
            <OnboardingPage />
          </CustomerLayout>
        }
      />
      <Route
        path="/customer/purchase/:onboardingId"
        element={
          <CustomerLayout>
            <PurchasePage />
          </CustomerLayout>
        }
      />
      <Route
        path="/customer/policies"
        element={
          <CustomerLayout>
            <PoliciesPage />
          </CustomerLayout>
        }
      />
      <Route
        path="/customer/policies/:policyId"
        element={
          <CustomerLayout>
            <PolicyDetailPage />
          </CustomerLayout>
        }
      />
      <Route
        path="/customer/policies/:policyId/review"
        element={
          <CustomerLayout>
            <ReviewRequestPage />
          </CustomerLayout>
        }
      />

      <Route
        path="/operations"
        element={
          <OperationsLayout>
            <OperationsOverviewPage />
          </OperationsLayout>
        }
      />
      <Route
        path="/operations/work-items"
        element={
          <OperationsLayout>
            <WorkItemsPage />
          </OperationsLayout>
        }
      />
      <Route
        path="/operations/policies/:policyId"
        element={
          <OperationsLayout>
            <PolicyOpsPage />
          </OperationsLayout>
        }
      />
      <Route
        path="/operations/reviews/:reviewId"
        element={
          <OperationsLayout>
            <RequireReview>
              <ReviewDecisionPage />
            </RequireReview>
          </OperationsLayout>
        }
      />
      <Route
        path="/operations/audit/:policyId"
        element={
          <OperationsLayout>
            <RequireAudit>
              <AuditPage />
            </RequireAudit>
          </OperationsLayout>
        }
      />

      <Route path="/not-authorized" element={<NotAuthorizedPage />} />
      <Route path="/service-unavailable" element={<ServiceUnavailablePage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
