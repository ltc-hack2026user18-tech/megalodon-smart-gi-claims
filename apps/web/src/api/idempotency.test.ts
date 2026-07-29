import { beforeEach, describe, expect, it } from 'vitest'
import {
  clearIdempotencyIntent,
  createIdempotencyKey,
  idempotencyKeyForIntent,
  stableSessionId,
} from './idempotency'

beforeEach(() => {
  sessionStorage.clear()
})

describe('createIdempotencyKey', () => {
  it('returns a UUID-shaped key', () => {
    const key = createIdempotencyKey()
    expect(key).toMatch(
      /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i,
    )
  })
})

describe('idempotencyKeyForIntent', () => {
  it('reuses the key for an exact retry', () => {
    const body = { quoteId: 'quote-1', consent: true }

    expect(idempotencyKeyForIntent('onboarding:quote-1', body)).toBe(
      idempotencyKeyForIntent('onboarding:quote-1', body),
    )
  })

  it('rotates the key when the request body changes', () => {
    const first = idempotencyKeyForIntent('quote', { benefit: 1000 })
    const second = idempotencyKeyForIntent('quote', { benefit: 2000 })

    expect(second).not.toBe(first)
  })

  it('creates a new key after a completed intent is cleared', () => {
    const first = idempotencyKeyForIntent('quote', { benefit: 1000 })
    clearIdempotencyIntent('quote')

    expect(idempotencyKeyForIntent('quote', { benefit: 1000 })).not.toBe(first)
  })
})

describe('stableSessionId', () => {
  it('keeps the generated business identifier stable for the session', () => {
    expect(stableSessionId('policy:purchase-1')).toBe(
      stableSessionId('policy:purchase-1'),
    )
  })
})
