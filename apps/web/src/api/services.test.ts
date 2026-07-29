import { afterEach, describe, expect, it, vi } from 'vitest'
import { setActorRefProvider } from './client'
import { downloadPolicyDocument } from './services'

describe('downloadPolicyDocument', () => {
  afterEach(() => {
    setActorRefProvider(null)
    vi.unstubAllGlobals()
  })

  it('uses the authenticated API client for PDF bytes', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response('%PDF-1.7 test', {
        status: 200,
        headers: { 'Content-Type': 'application/pdf' },
      }),
    )
    vi.stubGlobal('fetch', fetchMock)
    setActorRefProvider(() => 'customer:meera')

    const document = await downloadPolicyDocument('policy-123')

    expect(await document.text()).toBe('%PDF-1.7 test')
    expect(fetchMock).toHaveBeenCalledOnce()
    const [path, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    const headers = new Headers(init.headers)
    expect(path).toBe('/api/v1/policies/policy-123/document')
    expect(headers.get('Accept')).toBe('application/pdf')
    expect(headers.get('X-Actor-Ref')).toBe('customer:meera')
  })
})