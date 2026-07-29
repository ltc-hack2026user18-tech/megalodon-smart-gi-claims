import { expect, test } from '@playwright/test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const evidenceDir = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../../../../docs/evidence/web',
)

function isoDate(offsetDays: number): string {
  return new Date(Date.now() + offsetDays * 24 * 60 * 60 * 1000).toISOString()
}

const walkthroughRecording = process.env.PLAYWRIGHT_VIDEO === 'on'

async function holdWalkthrough(page: import('@playwright/test').Page, milliseconds = 2_500) {
  if (walkthroughRecording) {
    await page.waitForTimeout(milliseconds)
  }
}

test.describe('governed exception flow', () => {
  test('denial, review, recovery, and replay controls are visible end to end', async ({
    page,
    request,
  }) => {
    test.setTimeout(90_000)
    const policyId = crypto.randomUUID()
    const suffix = policyId.slice(0, 8)

    const quote = await request.post('/api/v1/quotes', {
      headers: {
        'Idempotency-Key': `e2e-quote-${policyId}`,
        'X-Actor-Ref': 'customer:meera',
      },
      data: {
        productVersion: 'weather-income-shield@1',
        coverStartsAt: isoDate(-1),
        coverEndsAt: isoDate(7),
        locationBucket: 'location:blr-zone-1',
        benefitMinorUnits: 150000,
      },
    })
    expect(quote.ok()).toBe(true)
    const quoteId = (await quote.json()).quoteId as string

    const onboarding = await request.post('/api/v1/onboarding', {
      headers: {
        'Idempotency-Key': `e2e-onboarding-${policyId}`,
        'X-Actor-Ref': 'customer:meera',
      },
      data: {
        quoteId,
        consentVersion: 'weather-cover-consent@1',
        consentHash: `sha256:e2e-consent-${suffix}`,
        payoutInstrumentTokenHash: `sha256:e2e-payment-${suffix}`,
      },
    })
    expect(onboarding.ok()).toBe(true)
    const onboardingId = (await onboarding.json()).onboardingId as string

    const purchase = await request.post('/api/v1/purchases', {
      headers: {
        'Idempotency-Key': `e2e-purchase-${policyId}`,
        'X-Actor-Ref': 'customer:meera',
      },
      data: { onboardingId, policyId },
    })
    expect(purchase.ok()).toBe(true)

    await page.goto('/customer/quote')
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await page.goto(`/operations/policies/${policyId}`)
    const observationRequestPromise = page.waitForRequest(
      (candidate) =>
        candidate.method() === 'POST' &&
        candidate.url().endsWith(`/api/v1/policies/${policyId}/observations`),
    )
    await page.getByRole('button', { name: /below threshold \(32 mm\)/i }).click()
    const observationRequest = await observationRequestPromise
    const observedEvent = observationRequest.postDataJSON() as {
      eventId: string
      observedAt: string
      rainfallMillimetres: number
      sourceHash: string
    }
    await expect(
      page.getByRole('heading', { name: /32 mm recorded/i }),
    ).toBeVisible()
    await expect(
      page.getByText(/rainfall reached 32 mm, below the 50 mm trigger/i),
    ).toBeVisible()
    await expect(page.getByText(/threshold not met/i).last()).toBeVisible()
    // Let the rainfall fill animation settle so evidence captures the final value.
    await page.waitForTimeout(1_100)
    await page.screenshot({
      path: path.join(evidenceDir, 'below-threshold-governed-decision.png'),
      fullPage: true,
    })
    await holdWalkthrough(page, 3_500)

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('meera')
    await expect(page).toHaveURL(/\/customer\/quote/)
    await page.goto(`/customer/policies/${policyId}`)
    await expect(page.getByRole('heading', { name: /32 mm recorded/i })).toBeVisible()
    await expect(page.getByText(/rainfall below trigger/i).first()).toBeVisible()
    await holdWalkthrough(page)
    await page.getByRole('link', { name: /request a review/i }).click()
    await expect(page.getByRole('heading', { name: /request a review/i })).toBeVisible()
    await page.getByRole('button', { name: /request a review/i }).click()
    await expect(page.getByRole('status')).toContainText(/review requested/i)
    await holdWalkthrough(page)

    const workItems = await request.get('/api/v1/operations/work-items?type=REVIEW', {
      headers: { 'X-Actor-Ref': 'claims-operator:arjun' },
    })
    expect(workItems.ok()).toBe(true)
    const reviewItem = ((await workItems.json()).items as Array<{
      policyId: string
      reviewId: string
    }>).find((item) => item.policyId === policyId)
    expect(reviewItem?.reviewId).toBeTruthy()
    const reviewId = reviewItem?.reviewId as string
    const reviewUrl = `/operations/reviews/${reviewId}?policyId=${policyId}`

    await page.goto('/customer/quote')
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await page.goto(reviewUrl)
    await expect(page).toHaveURL(/\/not-authorized$/)

    await page.goto('/customer/quote')
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('reviewer-maker')
    await expect(page).toHaveURL(/\/operations\/work-items\?type=REVIEW/)
    await expect(page.getByRole('heading', { name: /work items/i })).toBeVisible()
    await expect(page.getByRole('navigation', { name: /operations/i }).getByRole('link', { name: /^reviews$/i })).toBeVisible()
    const reviewRow = page.getByRole('row').filter({ hasText: policyId.slice(0, 8).toUpperCase() })
    await expect(reviewRow).toContainText(/review/i)
    await reviewRow.getByRole('link', { name: /open review/i }).click()
    await expect(page).toHaveURL(reviewUrl)
    await expect(page.getByRole('heading', { name: /review decision/i })).toBeVisible()
    await expect(page.getByText(/acting as reviewer \(maker\)/i)).toBeVisible()
    await page.screenshot({
      path: path.join(evidenceDir, 'review-ready-maker.png'),
      fullPage: true,
    })
    await holdWalkthrough(page, 3_000)

    await page.getByRole('button', { name: /approve review/i }).click()
    await expect(page.getByRole('status')).toContainText(/finalized/i)
    await page.screenshot({
      path: path.join(evidenceDir, 'review-maker-pending.png'),
      fullPage: true,
    })
    await holdWalkthrough(page)

    await page.getByRole('button', { name: /approve review/i }).click()
    await expect(page.getByRole('alert')).toContainText(/reviewer already voted/i)
    await page.screenshot({
      path: path.join(evidenceDir, 'review-duplicate-maker-rejected.png'),
      fullPage: true,
    })
    await holdWalkthrough(page)

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('reviewer-checker')
    await expect(page).toHaveURL(reviewUrl)
    await expect(page.getByText(/acting as reviewer \(checker\)/i)).toBeVisible()
    await page.getByRole('button', { name: /approve review/i }).click()
    await expect(page.getByRole('status')).toContainText(/maker-checker approval complete/i)
    await page.screenshot({
      path: path.join(evidenceDir, 'review-checker-approved.png'),
      fullPage: true,
    })
    await holdWalkthrough(page, 3_000)

    const duplicate = await request.post(`/api/v1/policies/${policyId}/observations`, {
      headers: {
        'Idempotency-Key': `e2e-observe-duplicate-${policyId}`,
        'X-Actor-Ref': 'claims-operator:arjun',
      },
      data: {
        ...observedEvent,
      },
    })
    expect(duplicate.ok()).toBe(true)
    expect(await duplicate.json()).toMatchObject({
      operationState: 'REJECTED',
      decisionReason: 'DUPLICATE_EVENT',
    })

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await page.goto(`/operations/policies/${policyId}`)
    await page.getByRole('button', { name: /pause automation/i }).click()
    await expect(page.getByText(/automation paused and audited/i)).toBeVisible()
    await holdWalkthrough(page, 1_500)
    await page.getByRole('button', { name: /resume automation/i }).click()
    await expect(page.getByText(/^automation resumed\.$/i)).toBeVisible()
    await holdWalkthrough(page, 1_500)

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('payout-operator')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await page.goto(`/operations/policies/${policyId}`)
    await expect(page).toHaveURL(new RegExp(`/operations/policies/${policyId}`))
    const firstPayoutResponsePromise = page.waitForResponse(
      (candidate) =>
        candidate.request().method() === 'POST' &&
        candidate.url().endsWith(`/api/v1/policies/${policyId}/payouts`),
    )
    await page.getByRole('button', { name: /initiate payout/i }).click()
    const firstPayoutResponse = await firstPayoutResponsePromise
    const firstPayout = (await firstPayoutResponse.json()) as {
      payoutId: string
      providerStatus: string
    }
    let settledPayoutId = firstPayout.payoutId
    let payoutReplayKey = firstPayoutResponse.request().headers()['idempotency-key']
    if (firstPayout.providerStatus === 'FAILED') {
      await expect(page.getByRole('status')).toContainText(/payout failed/i)
      await holdWalkthrough(page, 3_000)
      const successfulPayoutResponsePromise = page.waitForResponse(
        (candidate) =>
          candidate.request().method() === 'POST' &&
          candidate.url().endsWith(`/api/v1/policies/${policyId}/payouts`),
      )
      await page.getByRole('button', { name: /retry payout/i }).click()
      const successfulPayoutResponse = await successfulPayoutResponsePromise
      const successfulPayout = (await successfulPayoutResponse.json()) as {
        payoutId: string
        providerStatus: string
      }
      expect(successfulPayout.providerStatus).toBe('SUCCEEDED')
      settledPayoutId = successfulPayout.payoutId
      payoutReplayKey = successfulPayoutResponse.request().headers()['idempotency-key']
    } else {
      expect(firstPayout.providerStatus).toBe('SUCCEEDED')
    }
    await expect(page.getByRole('status')).toContainText(/payout succeeded/i)
    expect(payoutReplayKey).toBeTruthy()
    const payoutReplay = await request.post(`/api/v1/policies/${policyId}/payouts`, {
      headers: {
        'Idempotency-Key': payoutReplayKey,
        'X-Actor-Ref': 'payout:operator',
      },
    })
    expect(payoutReplay.ok()).toBe(true)
    expect((await payoutReplay.json()).payoutId).toBe(settledPayoutId)
    await page.screenshot({
      path: path.join(evidenceDir, 'payout-failure-retry-settled.png'),
      fullPage: true,
    })
    await holdWalkthrough(page, 3_000)

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('meera')
    await expect(page).toHaveURL(/\/customer\/quote/)
    await page.goto(`/customer/policies/${policyId}`)
    await expect(page.getByText(/payout completed/i).first()).toBeVisible()
    await expect(page.getByText(/your claim is settled/i)).toBeVisible()
    await holdWalkthrough(page, 3_000)

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('security-auditor')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await page.goto(`/operations/audit/${policyId}`)
    await expect(
      page.getByRole('heading', { name: /how this policy becomes a digital asset/i }),
    ).toBeVisible()
    await expect(page.getByText(/recomputed from the stored bytes and matches/i)).toBeVisible()
    await expect(page.getByRole('heading', { name: /never on ledger/i })).toBeVisible()
    await expect(page.getByText('RECORD_SETTLEMENT', { exact: true }).first()).toBeVisible()
    await page.screenshot({
      path: path.join(evidenceDir, 'exception-flow-audit-integrity.png'),
      fullPage: true,
    })
    await holdWalkthrough(page, 4_000)
  })
})
