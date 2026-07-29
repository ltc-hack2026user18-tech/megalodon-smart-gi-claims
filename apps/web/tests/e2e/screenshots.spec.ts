import { expect, test } from '@playwright/test'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const evidenceDir = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../../../../docs/evidence/web',
)

test.describe('visual evidence screenshots', () => {
  test('capture and validate quote at mobile and desktop', async ({ page }, testInfo) => {
    testInfo.setTimeout(60_000)

    await page.setViewportSize({ width: 360, height: 740 })
    await page.goto('/customer/quote')
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    const mobileLogo = page.locator('.app-header__logo')
    await expect(mobileLogo).toHaveCSS('width', '42px')
    await expect(page.getByRole('button', { name: /open menu/i })).toBeVisible()
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    ).toBe(true)
    await page.screenshot({
      path: path.join(evidenceDir, 'customer-quote-360.png'),
      fullPage: true,
    })

    await page.setViewportSize({ width: 1280, height: 800 })
    await page.reload()
    await expect(page.getByRole('navigation', { name: /customer/i })).toBeVisible()
    const desktopLogo = page.locator('.app-header__logo')
    expect(await desktopLogo.boundingBox()).toMatchObject({ width: 168 })
    await expect(page.getByRole('button', { name: /open menu/i })).toBeHidden()
    expect(
      await page.evaluate(() => {
        const list = document.querySelector('.app-nav ul')
        return list ? getComputedStyle(list).listStyleType : null
      }),
    ).toBe('none')
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    ).toBe(true)
    await page.screenshot({
      path: path.join(evidenceDir, 'customer-quote-desktop.png'),
      fullPage: true,
    })

    await page.goto('/customer/quote')
    await expect(page.getByLabel(/demo identity/i).first()).toBeVisible()
    await page.locator('[data-testid="demo-identity"]:visible').selectOption('arjun')
    await expect(page).toHaveURL(/\/operations\/?$/)
    await expect(page.getByRole('heading', { level: 1 })).not.toHaveText(/cannot access/i)
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    ).toBe(true)
    await page.screenshot({
      path: path.join(evidenceDir, 'operations-overview-desktop.png'),
      fullPage: true,
    })

    await page.goto('/operations/work-items')
    await expect(page).toHaveURL(/\/operations\/work-items/)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible({ timeout: 15000 })
    await page.screenshot({
      path: path.join(evidenceDir, 'operations-work-items-desktop.png'),
      fullPage: true,
    })
  })
})
