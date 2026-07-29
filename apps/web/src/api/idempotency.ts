export function createIdempotencyKey(): string {
  return crypto.randomUUID()
}

type StoredIntent = {
  fingerprint: string
  key: string
}

export function idempotencyKeyForIntent(intent: string, payload: unknown): string {
  const storageKey = `smartgi:idempotency:${intent}`
  const fingerprint = JSON.stringify(payload)
  const stored = sessionStorage.getItem(storageKey)

  if (stored) {
    try {
      const parsed = JSON.parse(stored) as StoredIntent
      if (parsed.fingerprint === fingerprint && parsed.key) {
        return parsed.key
      }
    } catch {
      sessionStorage.removeItem(storageKey)
    }
  }

  const key = createIdempotencyKey()
  sessionStorage.setItem(storageKey, JSON.stringify({ fingerprint, key }))
  return key
}

export function clearIdempotencyIntent(intent: string): void {
  sessionStorage.removeItem(`smartgi:idempotency:${intent}`)
}

export function stableSessionId(name: string): string {
  const storageKey = `smartgi:stable-id:${name}`
  const stored = sessionStorage.getItem(storageKey)
  if (stored) return stored
  const value = crypto.randomUUID()
  sessionStorage.setItem(storageKey, value)
  return value
}
