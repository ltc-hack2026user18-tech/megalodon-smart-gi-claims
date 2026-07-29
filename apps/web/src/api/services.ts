import { apiFetch, apiFetchBlob } from './client'
import { createIdempotencyKey } from './idempotency'
import type {
  ObservationDecision,
  Onboarding,
  OperationsMetrics,
  OperationsWorkItemPage,
  PayoutOperation,
  PlatformStatus,
  Product,
  PolicyAudit,
  PolicyIntegrity,
  PolicyAutomation,
  PolicyIssuance,
  PolicyNotifications,
  PolicyState,
  PolicySummaryPage,
  PolicyTimeline,
  Quote,
  ResolvedWeatherObservation,
  ReviewOperation,
} from './types'

export const CONSENT_VERSION = 'weather-cover-consent@1'

export function getPlatformStatus(): Promise<PlatformStatus> {
  return apiFetch('/api/v1/platform')
}

export function listProducts(): Promise<Product[]> {
  return apiFetch('/api/v1/products')
}

export function createQuote(body: {
  productVersion: string
  locationBucket: string
  coverStartsAt: string
  coverEndsAt: string
  benefitMinorUnits: number
}, idempotencyKey?: string): Promise<Quote> {
  return apiFetch('/api/v1/quotes', { method: 'POST', body, idempotencyKey })
}

export function completeOnboarding(body: {
  quoteId: string
  consentVersion: string
  consentHash: string
  payoutInstrumentTokenHash: string
}, idempotencyKey?: string): Promise<Onboarding> {
  return apiFetch('/api/v1/onboarding', { method: 'POST', body, idempotencyKey })
}

export function purchasePolicy(body: {
  onboardingId: string
  policyId: string
}, idempotencyKey?: string): Promise<PolicyIssuance> {
  return apiFetch('/api/v1/purchases', { method: 'POST', body, idempotencyKey })
}

export function listPolicies(cursor?: string): Promise<PolicySummaryPage> {
  const params = new URLSearchParams({ limit: '20' })
  if (cursor) {
    params.set('cursor', cursor)
  }
  return apiFetch(`/api/v1/policies?${params.toString()}`)
}

export function getPolicyState(policyId: string): Promise<PolicyState> {
  return apiFetch(`/api/v1/policies/${policyId}`)
}

export function getPolicyTimeline(policyId: string): Promise<PolicyTimeline> {
  return apiFetch(`/api/v1/policies/${policyId}/timeline`)
}

export function getPolicyNotifications(
  policyId: string,
): Promise<PolicyNotifications> {
  return apiFetch(`/api/v1/policies/${policyId}/notifications`)
}

export function getPolicyAutomation(policyId: string): Promise<PolicyAutomation> {
  return apiFetch(`/api/v1/policies/${policyId}/automation`)
}

export function pauseAutomation(
  policyId: string,
  reasonHash: string,
): Promise<PolicyAutomation> {
  return apiFetch(`/api/v1/policies/${policyId}/automation/pause`, {
    method: 'POST',
    body: { reasonHash },
  })
}

export function resumeAutomation(
  policyId: string,
  reasonHash: string,
): Promise<PolicyAutomation> {
  return apiFetch(`/api/v1/policies/${policyId}/automation/resume`, {
    method: 'POST',
    body: { reasonHash },
  })
}

export function submitObservation(
  policyId: string,
  body: {
    eventId: string
    observedAt: string
    rainfallMillimetres: number
    sourceHash: string
  },
  idempotencyKey = createIdempotencyKey(),
): Promise<ObservationDecision> {
  return apiFetch(`/api/v1/policies/${policyId}/observations`, {
    method: 'POST',
    body,
    idempotencyKey,
  })
}

export function resolveWeather(body: {
  latitude: number
  longitude: number
  date: string
}): Promise<ResolvedWeatherObservation> {
  return apiFetch('/api/v1/oracle/observations/resolve', {
    method: 'POST',
    body,
  })
}

export function requestReview(
  policyId: string,
  reasonHash: string,
  idempotencyKey?: string,
): Promise<ReviewOperation> {
  return apiFetch(`/api/v1/policies/${policyId}/reviews`, {
    method: 'POST',
    body: { reasonHash },
    idempotencyKey,
  })
}

export function submitReviewDecision(
  policyId: string,
  reviewId: string,
  body: { approved: boolean; reasonHash: string },
  idempotencyKey?: string,
): Promise<ReviewOperation> {
  return apiFetch(
    `/api/v1/policies/${policyId}/reviews/${reviewId}/decisions`,
    { method: 'POST', body, idempotencyKey },
  )
}

export function initiatePayout(
  policyId: string,
  idempotencyKey?: string,
): Promise<PayoutOperation> {
  return apiFetch(`/api/v1/policies/${policyId}/payouts`, {
    method: 'POST',
    idempotencyKey,
  })
}

export function getOperationsMetrics(): Promise<OperationsMetrics> {
  return apiFetch('/api/v1/operations/metrics')
}

export function listWorkItems(params: {
  type?: string
  status?: string
  cursor?: string
  limit?: number
}): Promise<OperationsWorkItemPage> {
  const search = new URLSearchParams()
  if (params.type) search.set('type', params.type)
  if (params.status) search.set('status', params.status)
  if (params.cursor) search.set('cursor', params.cursor)
  if (params.limit) search.set('limit', String(params.limit))
  const query = search.toString()
  return apiFetch(`/api/v1/operations/work-items${query ? `?${query}` : ''}`)
}

export function getAuditEvents(policyId: string): Promise<PolicyAudit> {
  return apiFetch(`/api/v1/policies/${policyId}/audit-events`)
}

export function getPolicyIntegrity(policyId: string): Promise<PolicyIntegrity> {
  return apiFetch(`/api/v1/operations/policies/${policyId}/integrity`)
}

export function downloadPolicyDocument(policyId: string): Promise<Blob> {
  return apiFetchBlob(`/api/v1/policies/${policyId}/document`, {
    headers: { Accept: 'application/pdf' },
  })
}
