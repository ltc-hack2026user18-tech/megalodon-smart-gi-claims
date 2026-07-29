export type Retryability =
  | 'safe-read'
  | 'same-request-only'
  | 'reconcile-first'
  | 'not-retryable'

export type UiApiError = {
  status: number
  code?: string
  message: string
  fieldErrors?: Record<string, string>
  correlationId?: string
  retryability: Retryability
}

export class ApiClientError extends Error {
  readonly ui: UiApiError

  constructor(ui: UiApiError) {
    super(ui.message)
    this.name = 'ApiClientError'
    this.ui = ui
  }
}

function retryabilityForStatus(status: number): Retryability {
  if (status === 409 || status === 412) {
    return 'reconcile-first'
  }
  if (status >= 500 || status === 408 || status === 429) {
    return 'same-request-only'
  }
  if (status >= 400) {
    return 'not-retryable'
  }
  return 'safe-read'
}

export async function toUiApiError(response: Response): Promise<UiApiError> {
  const correlationId =
    response.headers.get('X-Correlation-Id') ??
    response.headers.get('x-correlation-id') ??
    undefined

  let code: string | undefined
  let message = response.statusText || 'Request failed'
  let fieldErrors: Record<string, string> | undefined

  try {
    const body = (await response.json()) as {
      code?: string
      message?: string
      title?: string
      detail?: string
      fieldErrors?: Record<string, string>
      errors?: Record<string, string>
    }
    code = body.code
    message = body.message ?? body.detail ?? body.title ?? message
    fieldErrors = body.fieldErrors ?? body.errors
  } catch {
    // Non-JSON error bodies are normalized to status text.
  }

  return {
    status: response.status,
    code,
    message,
    fieldErrors,
    correlationId,
    retryability: retryabilityForStatus(response.status),
  }
}
