import { expect, test } from '@playwright/test'

test.describe('operations smoke', () => {
  test.use({ viewport: { width: 1280, height: 800 } })

  test('workforce persona can open overview and work queue', async ({ page }) => {
    await page.goto('/customer/quote')
    await expect(page.getByLabel(/demo identity/i).first()).toBeVisible()
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible({ timeout: 15000 })
    await expect(page.getByRole('heading', { level: 1 })).not.toHaveText(/cannot access/i)

    await page.getByRole('navigation', { name: /operations/i }).getByRole('link', { name: /work items/i }).click()
    await expect(page).toHaveURL(/\/operations\/work-items/)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  })

  test('reviewer personas land on the review queue and can open overview metrics', async ({
    page,
  }) => {
    await page.goto('/customer/quote')
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('reviewer-maker')
    await expect(page).toHaveURL(/\/operations\/work-items\?type=REVIEW/)
    await expect(page.getByRole('heading', { name: /work items/i })).toBeVisible()
    await expect(
      page.getByRole('navigation', { name: /operations/i }).getByRole('link', { name: /^reviews$/i }),
    ).toBeVisible()

    await page
      .getByRole('navigation', { name: /operations/i })
      .getByRole('link', { name: /overview/i })
      .click()
    await expect(page).toHaveURL(/\/operations\/?$/)
    await expect(page.getByRole('heading', { name: /operations overview/i })).toBeVisible()
    await expect(page.getByText(/the authenticated actor is not permitted/i)).toHaveCount(0)
    await expect(page.getByRole('heading', { name: /operational performance/i })).toBeVisible({
      timeout: 15000,
    })

    await page.locator('[data-testid="demo-identity"]:visible').selectOption('reviewer-checker')
    await expect(page).toHaveURL(/\/operations\/work-items\?type=REVIEW/)
  })
})
