import { expect, test } from '@playwright/test'
import { readFile } from 'node:fs/promises'

function isoDateOnly(offsetDays: number): string {
  const date = new Date()
  date.setUTCHours(0, 0, 0, 0)
  date.setUTCDate(date.getUTCDate() + offsetDays)
  return date.toISOString().slice(0, 10)
}

test.describe('customer main path', () => {
  test.use({ viewport: { width: 360, height: 740 } })

  test('quote form shows validation summary on empty submit', async ({ page }) => {
    await page.goto('/customer/quote')
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    await page.getByLabel(/cover start/i).fill('')
    await page.getByLabel(/cover end/i).fill('')
    await page.getByRole('button', { name: /get a quote/i }).click()
    const summary = page.locator('.error-summary')
    await expect(summary).toBeVisible()
    await expect(summary).toBeFocused()
    await expect(page.getByText('There is a problem')).toBeVisible()
    await summary.getByRole('link', { name: /cover start/i }).click()
    await expect(page.getByLabel(/cover start/i)).toBeFocused()
  })

  test('quote form blocks cover longer than the product maximum', async ({ page }) => {
    await page.goto('/customer/quote')
    await expect(page.getByText(/cover up to 28 days/i)).toBeVisible({ timeout: 15000 })
    await page.getByLabel(/full name/i).fill('Meera Nair')
    await page.getByLabel(/^Location$/i).selectOption({ index: 0 })
    await page.getByLabel(/cover start/i).fill(isoDateOnly(0))
    await page.getByLabel(/cover end/i).fill(isoDateOnly(60))
    await page.getByLabel(/benefit amount/i).fill('1500')
    await page.getByRole('button', { name: /get a quote/i }).click()
    await expect(page.locator('#coverEnd-error')).toHaveText(
      /cover period can be at most 28 days/i,
    )
    await expect(page).toHaveURL(/\/customer\/quote\/?$/)
  })

  test('customer can quote, onboard, buy, and open policy', async ({ page }) => {
    await page.goto('/customer/quote')
    await page.getByLabel(/full name/i).fill('Meera Nair')
    await page.getByLabel(/^Location$/i).selectOption({ index: 0 })
    await page.getByLabel(/cover start/i).fill(isoDateOnly(0))
    await page.getByLabel(/cover end/i).fill(isoDateOnly(7))
    await page.getByLabel(/benefit amount/i).fill('1500')
    await page.getByRole('button', { name: /get a quote/i }).click()
    await expect(page).toHaveURL(/\/customer\/quote\//, { timeout: 20000 })
    await expect(page.getByText(/₹|premium|GST/i).first()).toBeVisible()

    await page.getByRole('button', { name: /^Continue$/i }).click()
    await expect(page).toHaveURL(/\/customer\/onboarding\//)
    await page.getByLabel(/synthetic cover consent/i).check()
    await page.getByLabel(/data processed/i).check()
    await page.getByRole('button', { name: /^Continue$/i }).click()
    await page.getByRole('button', { name: /confirm and continue/i }).click()
    await expect(page).toHaveURL(/\/customer\/purchase\//, { timeout: 20000 })

    await page.getByRole('button', { name: /buy cover/i }).click()
    await expect(page).toHaveURL(/\/customer\/policies\//, { timeout: 45000 })
    const downloadButton = page.getByRole('button', { name: /download policy document/i })
    await expect(downloadButton).toBeVisible()
    const downloadPromise = page.waitForEvent('download')
    await downloadButton.click()
    const download = await downloadPromise
    const downloadPath = await download.path()
    expect(downloadPath).not.toBeNull()
    const pdfBytes = await readFile(downloadPath as string)
    expect(pdfBytes.length).toBeGreaterThan(5)
    expect(pdfBytes.subarray(0, 5).toString('ascii')).toBe('%PDF-')
    const policyId = new URL(page.url()).pathname.split('/').at(-1)
    expect(policyId).toBeTruthy()

    await page.getByRole('button', { name: /open menu/i }).click()
    await page.getByRole('navigation', { name: /customer/i }).getByRole('link', { name: /your policies/i }).click()
    await expect(page).toHaveURL(/\/customer\/policies\/?$/)
    await expect(page.getByRole('link', { name: /view policy/i }).first()).toBeVisible({
      timeout: 15000,
    })

    await page.getByRole('button', { name: /open menu/i }).click()
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('security-auditor')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await page.goto(`/operations/audit/${policyId}`)
    await expect(
      page.getByRole('heading', { name: /how this policy becomes a digital asset/i }),
    ).toBeVisible()
    await expect(page.getByText(/recomputed from the stored bytes and matches/i)).toBeVisible()
    await expect(page.getByRole('heading', { name: /recorded on ledger/i })).toBeVisible()
    await expect(page.getByRole('heading', { name: /never on ledger/i })).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  })
})
