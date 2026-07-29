export type PollOptions<T> = {
  fetch: () => Promise<T>
  isDone: (value: T) => boolean
  maxAttempts?: number
  initialDelayMs?: number
  maxDelayMs?: number
  signal?: AbortSignal
}

export type PollResult<T> =
  | { status: 'completed'; value: T; attempts: number }
  | { status: 'timeout'; lastValue: T | null; attempts: number }
  | { status: 'aborted'; attempts: number }

function delay(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new DOMException('Aborted', 'AbortError'))
      return
    }
    const timer = window.setTimeout(resolve, ms)
    signal?.addEventListener(
      'abort',
      () => {
        window.clearTimeout(timer)
        reject(new DOMException('Aborted', 'AbortError'))
      },
      { once: true },
    )
  })
}

export async function pollWithBackoff<T>(
  options: PollOptions<T>,
): Promise<PollResult<T>> {
  const maxAttempts = options.maxAttempts ?? 12
  const initialDelayMs = options.initialDelayMs ?? 400
  const maxDelayMs = options.maxDelayMs ?? 4_000

  let attempts = 0
  let delayMs = initialDelayMs
  let lastValue: T | null = null

  while (attempts < maxAttempts) {
    if (options.signal?.aborted) {
      return { status: 'aborted', attempts }
    }

    attempts += 1
    lastValue = await options.fetch()

    if (options.isDone(lastValue)) {
      return { status: 'completed', value: lastValue, attempts }
    }

    if (attempts >= maxAttempts) {
      break
    }

    await delay(delayMs, options.signal)
    delayMs = Math.min(Math.round(delayMs * 1.6), maxDelayMs)
  }

  return { status: 'timeout', lastValue, attempts }
}
