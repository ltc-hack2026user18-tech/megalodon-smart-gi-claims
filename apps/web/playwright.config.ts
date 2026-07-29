import { defineConfig, devices } from '@playwright/test'

export default defineConfig({
  testDir: './tests',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 2 : 0,
  use: {
    baseURL: 'http://127.0.0.1:5173',
    trace: 'on-first-retry',
    // Set PLAYWRIGHT_VIDEO=on to capture fallback walkthrough artifacts under test-results/.
    video: process.env.PLAYWRIGHT_VIDEO === 'on' ? 'on' : 'off',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
      testMatch: /e2e\/.*\.spec\.ts/,
    },
    {
      name: 'accessibility',
      use: { ...devices['Desktop Chrome'] },
      testMatch: /accessibility\/.*\.spec\.ts/,
    },
    {
      // Runs against a deployed environment rather than the local dev server.
      // Requires DEPLOYED_BASE_URL and DEPLOYED_PASSCODE.
      name: 'deployed',
      use: {
        ...devices['Pixel 7'],
        baseURL: process.env.DEPLOYED_BASE_URL ?? 'http://127.0.0.1:5173',
      },
      testMatch: /deployed\/.*\.spec\.ts/,
    },
  ],
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1 --port 5173',
    url: 'http://127.0.0.1:5173',
    reuseExistingServer: !process.env.CI,
  },
})
