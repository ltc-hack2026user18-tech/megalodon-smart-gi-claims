import { ApiClientError, toUiApiError } from './errors'
import { createIdempotencyKey } from './idempotency'
import { DEMO_AUTH_ENABLED, getDemoToken } from '../auth/demo-session'

const DEV_PERSONAS_ENABLED =
  import.meta.env.DEV || import.meta.env.VITE_DEV_PERSONAS === 'true'

export type ApiRequestOptions = {
  method?: string
  body?: unknown
  headers?: HeadersInit
  idempotencyKey?: string
  actorRef?: string | null
  signal?: AbortSignal
}

let actorRefProvider: (() => string | null) | null = null

export function setActorRefProvider(provider: (() => string | null) | null): void {
  actorRefProvider = provider
}

async function apiFetchResponse(
  path: string,
  options: ApiRequestOptions = {},
): Promise<Response> {
  const method = (options.method ?? 'GET').toUpperCase()
  const headers = new Headers(options.headers)
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json')
  }

  if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json')
  }

  const isMutation = !['GET', 'HEAD', 'OPTIONS'].includes(method)
  if (isMutation) {
    headers.set(
      'Idempotency-Key',
      options.idempotencyKey ?? createIdempotencyKey(),
    )
  }

  const actorRef =
    options.actorRef !== undefined
      ? options.actorRef
      : actorRefProvider?.() ?? null
  if (actorRef && DEV_PERSONAS_ENABLED) {
    headers.set('X-Actor-Ref', actorRef)
  }

  // Publicly reachable deployments require a signed session; the API does not
  // trust X-Actor-Ref there, so a role cannot be changed by editing a header.
  if (DEMO_AUTH_ENABLED) {
    const token = getDemoToken()
    if (token) {
      headers.set('Authorization', `Bearer ${token}`)
    }
  }

  const response = await fetch(path, {
    method,
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
    signal: options.signal,
  })

  if (!response.ok) {
    throw new ApiClientError(await toUiApiError(response))
  }

  return response
}

export async function apiFetch<T>(
  path: string,
  options: ApiRequestOptions = {},
): Promise<T> {
  const response = await apiFetchResponse(path, options)

  if (response.status === 204) {
    return undefined as T
  }

  return (await response.json()) as T
}

export async function apiFetchBlob(
  path: string,
  options: ApiRequestOptions = {},
): Promise<Blob> {
  return (await apiFetchResponse(path, options)).blob()
}
