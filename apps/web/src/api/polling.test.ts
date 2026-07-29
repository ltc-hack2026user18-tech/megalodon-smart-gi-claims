import { describe, expect, it } from 'vitest'
import { pollWithBackoff } from './polling'

describe('pollWithBackoff', () => {
  it('completes when predicate is satisfied', async () => {
    let attempts = 0
    const result = await pollWithBackoff({
      maxAttempts: 5,
      initialDelayMs: 1,
      maxDelayMs: 2,
      fetch: async () => {
        attempts += 1
        return attempts
      },
      isDone: (value) => value >= 2,
    })
    expect(result.status).toBe('completed')
    if (result.status === 'completed') {
      expect(result.value).toBe(2)
    }
  })

  it('times out when predicate never passes', async () => {
    const result = await pollWithBackoff({
      maxAttempts: 2,
      initialDelayMs: 1,
      maxDelayMs: 2,
      fetch: async () => 0,
      isDone: () => false,
    })
    expect(result.status).toBe('timeout')
  })
})
