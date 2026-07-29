import type { Onboarding, Quote } from './types'

const QUOTES_KEY = 'smartgi.session.quotes'
const ONBOARDING_KEY = 'smartgi.session.onboarding'

function readMap<T>(key: string): Record<string, T> {
  try {
    const raw = sessionStorage.getItem(key)
    if (!raw) {
      return {}
    }
    return JSON.parse(raw) as Record<string, T>
  } catch {
    return {}
  }
}

function writeMap<T>(key: string, value: Record<string, T>): void {
  sessionStorage.setItem(key, JSON.stringify(value))
}

export function saveQuote(quote: Quote): void {
  const quotes = readMap<Quote>(QUOTES_KEY)
  quotes[quote.quoteId] = quote
  writeMap(QUOTES_KEY, quotes)
}

export function getQuote(quoteId: string): Quote | null {
  return readMap<Quote>(QUOTES_KEY)[quoteId] ?? null
}

export function saveOnboarding(onboarding: Onboarding): void {
  const items = readMap<Onboarding>(ONBOARDING_KEY)
  items[onboarding.onboardingId] = onboarding
  writeMap(ONBOARDING_KEY, items)
}

export function getOnboarding(onboardingId: string): Onboarding | null {
  return readMap<Onboarding>(ONBOARDING_KEY)[onboardingId] ?? null
}

export function getOnboardingForQuote(quoteId: string): Onboarding | null {
  const items = Object.values(readMap<Onboarding>(ONBOARDING_KEY))
  return items.find((item) => item.quoteId === quoteId) ?? null
}

const POLICYHOLDER_NAME_KEY = 'smartgi.session.policyholderName'

// Demo-only: not sent to the API. Keyed by quoteId and, after purchase, by policyId too.
export function savePolicyholderName(key: string, name: string): void {
  const names = readMap<string>(POLICYHOLDER_NAME_KEY)
  names[key] = name
  writeMap(POLICYHOLDER_NAME_KEY, names)
}

export function getPolicyholderName(key: string): string | null {
  return readMap<string>(POLICYHOLDER_NAME_KEY)[key] ?? null
}

const POLICY_COVER_WINDOW_KEY = 'smartgi.session.policyCoverWindow'

export interface PolicyCoverWindow {
  startsAt: string
  endsAt: string
}

// Demo-only: not sent to the API. Keyed by policyId after purchase.
export function savePolicyCoverWindow(policyId: string, window: PolicyCoverWindow): void {
  const windows = readMap<PolicyCoverWindow>(POLICY_COVER_WINDOW_KEY)
  windows[policyId] = window
  writeMap(POLICY_COVER_WINDOW_KEY, windows)
}

export function getPolicyCoverWindow(policyId: string): PolicyCoverWindow | null {
  return readMap<PolicyCoverWindow>(POLICY_COVER_WINDOW_KEY)[policyId] ?? null
}

const POLICY_OBSERVATION_KEY = 'smartgi.session.policyObservation'

export interface PolicyObservation {
  rainfallMillimetres: number
  observedAt: string
  outcome: string
}

// Demo-only: mirrors the observation submitted through the operations console in
// this browser session so the customer view can show the exact measured value.
// The API remains the authority for the decision itself; this never invents a
// reading, and the customer view falls back to a waiting state when it is absent.
export function savePolicyObservation(
  policyId: string,
  observation: PolicyObservation,
): void {
  const observations = readMap<PolicyObservation>(POLICY_OBSERVATION_KEY)
  observations[policyId] = observation
  writeMap(POLICY_OBSERVATION_KEY, observations)
}

export function getPolicyObservation(policyId: string): PolicyObservation | null {
  return readMap<PolicyObservation>(POLICY_OBSERVATION_KEY)[policyId] ?? null
}
