import { expect, test } from '@playwright/test'

/**
 * Smoke test for a deployed demonstration environment.
 *
 * Proves the token-authenticated build works in a real browser against real
 * infrastructure: the application refuses anonymous access, a signed session is
 * issued only for a valid access code, the customer journey completes, and a
 * persona switch re-mints a session carrying different authority.
 *
 * Run with:
 *   $env:DEPLOYED_BASE_URL='https://...'; $env:DEPLOYED_PASSCODE='...'
 *   npx playwright test --project=deployed
 */

const passcode = process.env.DEPLOYED_PASSCODE ?? ''

function isoDate(offsetDays: number): string {
  const date = new Date()
  date.setUTCHours(0, 0, 0, 0)
  date.setUTCDate(date.getUTCDate() + offsetDays)
  return date.toISOString().slice(0, 10)
}

test.describe('deployed demonstration', () => {
  test.skip(!process.env.DEPLOYED_BASE_URL, 'DEPLOYED_BASE_URL is not set')
  test.skip(!passcode, 'DEPLOYED_PASSCODE is not set')
  test.setTimeout(180_000)

  test('anonymous access is refused and a signed session completes the journey', async ({
    page,
  }) => {
    const consoleErrors: string[] = []
    const failedResponses: string[] = []
    page.on('console', (message) => {
      if (message.type() === 'error') consoleErrors.push(message.text())
    })
    page.on('response', (response) => {
      if (response.status() >= 400) {
        failedResponses.push(`${response.status()} ${response.request().method()} ${response.url()}`)
      }
    })

    await page.goto('/customer/quote')
    await expect(page).toHaveURL(/\/sign-in/)
    await expect(
      page.getByRole('heading', { name: /sign in to the demonstration/i }),
    ).toBeVisible()

    await page.getByLabel(/access code/i).fill('not-the-code')
    await page.getByRole('button', { name: /^Sign in$/i }).click()
    await expect(page.locator('.error-summary')).toBeVisible()
    await expect(page).toHaveURL(/\/sign-in/)

    await page.selectOption('#persona', 'meera')
    await page.getByLabel(/access code/i).fill(passcode)
    await page.getByRole('button', { name: /^Sign in$/i }).click()
    await expect(page).not.toHaveURL(/\/sign-in/, { timeout: 30_000 })

    // The rejected attempt above legitimately produces a 403 the browser logs.
    // Everything from here on must be clean.
    consoleErrors.length = 0
    failedResponses.length = 0

    await page.goto('/customer/quote')
    await page.getByLabel(/full name/i).fill('Meera Nair')
    await page.getByLabel(/^Location$/i).selectOption({ index: 0 })
    await page.getByLabel(/cover start/i).fill(isoDate(0))
    await page.getByLabel(/cover end/i).fill(isoDate(7))
    await page.getByLabel(/benefit amount/i).fill('5000')
    await page.getByRole('button', { name: /get a quote/i }).click()
    await expect(page).toHaveURL(/\/customer\/quote\/.+/, { timeout: 30_000 })

    await page.getByRole('button', { name: /^Continue$/i }).click()
    await expect(page).toHaveURL(/\/customer\/onboarding\//, { timeout: 30_000 })
    await page.getByLabel(/synthetic cover consent/i).check()
    await page.getByLabel(/data processed/i).check()
    await page.getByRole('button', { name: /^Continue$/i }).click()
    await page.getByRole('button', { name: /confirm and continue/i }).click()
    await expect(page).toHaveURL(/\/customer\/purchase\//, { timeout: 30_000 })

    await page.getByRole('button', { name: /buy cover/i }).click()
    await expect(page).toHaveURL(/\/customer\/policies\/.+/, { timeout: 90_000 })
    const policyId = new URL(page.url()).pathname.split('/').at(-1)
    expect(policyId).toBeTruthy()

    await expect(
      page.getByRole('heading', { name: /pays at \d+ mm|\d+ mm recorded/i }),
    ).toBeVisible()

    await page.getByRole('button', { name: /open menu/i }).click()
    await page
      .locator('[data-testid="demo-identity"]:visible')
      .selectOption('security-auditor')
    // The application re-mints a signed session and then routes the new persona
    // to its home. Wait for that rather than racing it.
    await expect(page).toHaveURL(/\/operations\/?$/, { timeout: 30_000 })
    await page.goto(`/operations/audit/${policyId}`)
    await expect(
      page.getByRole('heading', { name: /how this policy becomes a digital asset/i }),
    ).toBeVisible({ timeout: 30_000 })
    await expect(
      page.getByText(/recomputed from the stored bytes and matches/i),
    ).toBeVisible()

    expect(
      consoleErrors,
      `console errors: ${consoleErrors.join(' | ')} :: failed responses: ${failedResponses.join(' | ')}`,
    ).toHaveLength(0)
  })
})
