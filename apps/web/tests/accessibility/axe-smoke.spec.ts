import AxeBuilder from '@axe-core/playwright'
import { expect, test } from '@playwright/test'

async function assertNoSeriousAxeViolations(page: import('@playwright/test').Page) {
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'])
    .analyze()
  const serious = results.violations.filter(
    (violation) =>
      violation.impact === 'serious' || violation.impact === 'critical',
  )
  expect(serious, JSON.stringify(serious, null, 2)).toEqual([])
}

test.describe('accessibility smoke', () => {
  test('quote page has no serious or critical axe violations', async ({ page }) => {
    await page.goto('/customer/quote')
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    await assertNoSeriousAxeViolations(page)
  })

  test('operations overview has no serious or critical axe violations', async ({ page }) => {
    await page.goto('/customer/quote')
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible({ timeout: 15000 })
    await expect(page.getByRole('heading', { level: 1 })).not.toHaveText(/cannot access/i)
    await assertNoSeriousAxeViolations(page)
  })

  test('customer portfolio has no serious or critical axe violations', async ({ page }) => {
    await page.goto('/customer/policies')
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    await assertNoSeriousAxeViolations(page)
  })

  test('operations work queue has no serious or critical axe violations', async ({ page }) => {
    await page.goto('/customer/quote')
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await page.goto('/operations/work-items')
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    await assertNoSeriousAxeViolations(page)
  })

  test('quote reflows at 320px with enlarged text and reduced motion', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 720 })
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await page.goto('/customer/quote')
    await page.evaluate(() => {
      document.documentElement.style.fontSize = '200%'
    })

    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    ).toBe(true)

    await page.getByRole('button', { name: /open menu/i }).focus()
    await page.keyboard.press('Enter')
    await expect(page.getByRole('navigation', { name: /customer/i })).toBeVisible()
  })

  test('every primary route reflows at 320px with enlarged text', async ({ page }) => {
    // Product names, location names, and opaque policy references are server
    // owned and can contain long unbreakable tokens. Reflow must hold on every
    // route a customer or operator can reach, not only the quote form.
    const routes = [
      '/customer/quote',
      '/customer/policies',
      '/operations',
      '/operations/work-items',
    ]

    await page.setViewportSize({ width: 320, height: 720 })
    for (const route of routes) {
      await page.goto(route)
      await page.evaluate(() => {
        document.documentElement.style.fontSize = '200%'
      })
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
      const overflow = await page.evaluate(() => ({
        scrollWidth: document.documentElement.scrollWidth,
        clientWidth: document.documentElement.clientWidth,
      }))
      expect(
        overflow.scrollWidth,
        `${route} overflows: scrollWidth ${overflow.scrollWidth} > clientWidth ${overflow.clientWidth}`,
      ).toBeLessThanOrEqual(overflow.clientWidth)
    }
  })

  test('quote remains operable in forced colors', async ({ page }) => {
    await page.emulateMedia({ forcedColors: 'active' })
    await page.goto('/customer/quote')
    await expect(page.getByRole('button', { name: /get a quote/i })).toBeVisible()
    await page.getByRole('button', { name: /get a quote/i }).focus()
    await assertNoSeriousAxeViolations(page)
  })
})
