import { expect, test, type Page } from '@playwright/test'

const env = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env
const username = env?.SDRTRUNK_WEB_USERNAME ?? 'tester'
const password = env?.SDRTRUNK_WEB_PASSWORD ?? 'test-pass'

function escapeRegex(value: string) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

async function signIn(page: Page, redirectTo: string) {
  await page.goto(redirectTo)
  await expect(page).toHaveURL(/\/login/)

  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page).toHaveURL(new RegExp(`${escapeRegex(redirectTo)}$`))
}

test('redirects to login and resumes the requested diagnostics route', async ({ page }) => {
  await signIn(page, '/diagnostics')

  await expect(page).toHaveURL(/\/diagnostics$/)
  await expect(page.getByRole('heading', { name: 'Diagnostics' })).toBeVisible()
  await expect(page.getByText('Diagnostic Reports')).toBeVisible()
  await expect(page.getByText('Log Viewer')).toBeVisible()
})

test('dashboard loads live status and diagnostics report downloads respond', async ({ page }) => {
  await signIn(page, '/dashboard')

  await expect(page).toHaveURL(/\/dashboard$/)
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible()
  await expect(page.getByText(/Live updates (connected|reconnecting)/)).toBeVisible()

  await page.getByRole('link', { name: 'Diagnostics' }).click()
  await expect(page).toHaveURL(/\/diagnostics$/)

  const processingResponse = page.waitForResponse(response => {
    return response.url().endsWith('/api/v1/diagnostics/reports/processing')
      && response.request().method() === 'GET'
      && response.status() === 200
  })

  await page.getByRole('button', { name: 'Download Processing Report' }).click()

  const response = await processingResponse
  expect(response.headers()['content-disposition']).toContain('attachment')
  await expect(page.getByText('Failed to generate processing report')).toHaveCount(0)
})

test('dirty-guard editor routes render without data-router crashes', async ({ page }) => {
  const pageErrors: string[] = []
  page.on('pageerror', error => {
    pageErrors.push(error.message)
  })

  await signIn(page, '/tuners')

  await expect(page).toHaveURL(/\/tuners$/)
  await expect(page.getByRole('heading', { name: 'Tuners' })).toBeVisible()

  const routes = [
    { navLabel: 'Aliases', url: /\/aliases$/, heading: 'All Aliases' },
    { navLabel: 'Broadcasts', url: /\/broadcasts$/, heading: 'Broadcast Configurations' },
    { navLabel: 'Channel Maps', url: /\/channel-maps$/, heading: 'Channel Maps' },
    { navLabel: 'Settings', url: /\/settings$/, heading: 'Application' },
  ]

  for (const route of routes) {
    await page.getByRole('link', { name: route.navLabel, exact: true }).click()
    await expect(page).toHaveURL(route.url)
    await expect(page.getByRole('heading', { name: route.heading })).toBeVisible()
    await expect(page.getByText('Something went wrong')).toHaveCount(0)
  }

  expect(
    pageErrors.some(message => message.includes('useBlocker must be used within a data router')),
  ).toBeFalsy()
})