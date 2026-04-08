import { expect, test } from '@playwright/test'
import { escapeRegex, signIn } from './helpers/auth'

test('redirects to login and resumes the requested diagnostics route', async ({ page }) => {
  await signIn(page, '/diagnostics')

  await expect(page).toHaveURL(new RegExp(`${escapeRegex('/diagnostics')}$`))
  await expect(page.getByRole('heading', { name: 'Diagnostics' })).toBeVisible()
  await expect(page.getByText('Diagnostic Reports')).toBeVisible()
  await expect(page.getByText('Log Viewer')).toBeVisible()
})

test('dashboard loads live status and diagnostics report downloads respond', async ({ page }) => {
  await signIn(page, '/dashboard')

  await expect(page).toHaveURL(new RegExp(`${escapeRegex('/dashboard')}$`))
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible()
  await expect(page.getByText(/Live updates (connected|reconnecting)/)).toBeVisible()

  await page.getByRole('link', { name: 'Diagnostics' }).click()
  await expect(page).toHaveURL(new RegExp(`${escapeRegex('/diagnostics')}$`))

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

  await expect(page).toHaveURL(new RegExp(`${escapeRegex('/tuners')}$`))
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