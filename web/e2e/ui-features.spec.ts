import { expect, test, type Page } from '@playwright/test'

const env = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env
const username = env?.SDRTRUNK_WEB_USERNAME ?? 'tester'
const password = env?.SDRTRUNK_WEB_PASSWORD ?? 'test-pass'

async function signIn(page: Page, redirectTo: string) {
  await page.goto(redirectTo)
  await expect(page).toHaveURL(/\/login/)

  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page).toHaveURL(new RegExp(`${redirectTo}$`))
}

test('sidebar collapses and expands via toggle button', async ({ page }) => {
  await signIn(page, '/dashboard')
  await expect(page).toHaveURL(/\/dashboard$/)

  // Sidebar should be visible with nav labels initially.
  const dashboardLink = page.getByRole('link', { name: 'Dashboard', exact: true })
  await expect(dashboardLink).toBeVisible()

  // Collapse the sidebar.
  await page.getByRole('button', { name: 'Collapse sidebar' }).click()

  // Nav link text should no longer be visible; only icon buttons remain.
  await expect(dashboardLink).not.toBeVisible()

  // Expand it again.
  await page.getByRole('button', { name: 'Expand sidebar' }).click()

  // Nav labels should be visible again.
  await expect(page.getByRole('link', { name: 'Dashboard', exact: true })).toBeVisible()
})

test('notifications settings section renders with permission UI', async ({ page }) => {
  await signIn(page, '/settings/notifications')

  await expect(page).toHaveURL(/\/settings\/notifications$/)
  await expect(page.getByRole('heading', { name: 'Notifications' })).toBeVisible()
  await expect(page.getByText('Desktop Notifications')).toBeVisible()
  await expect(page.getByText('Keyboard Shortcuts')).toBeVisible()

  // Keyboard shortcut table should be present.
  await expect(page.getByText('Toggle audio play / stop')).toBeVisible()
  await expect(page.getByText('Toggle mute')).toBeVisible()
})

test('audio player play button responds to k keyboard shortcut', async ({ page }) => {
  await signIn(page, '/dashboard')
  await expect(page).toHaveURL(/\/dashboard$/)

  // The audio player play button should be in its Play state initially.
  const playButton = page.getByRole('button', { name: 'Play' })
  await expect(playButton).toBeVisible()
  await expect(playButton).toHaveAttribute('aria-pressed', 'false')

  // Press 'k' — should toggle to playing state.
  await page.keyboard.press('k')
  await expect(page.getByRole('button', { name: 'Stop playback' })).toBeVisible()

  // Press 'k' again — should toggle back to stopped.
  await page.keyboard.press('k')
  await expect(page.getByRole('button', { name: 'Play' })).toBeVisible()
})

test('audio player mute button responds to m keyboard shortcut', async ({ page }) => {
  await signIn(page, '/dashboard')
  await expect(page).toHaveURL(/\/dashboard$/)

  // Mute toggle button should be visible.
  const muteButton = page.getByRole('button', { name: /^mute$/i })
  await expect(muteButton).toBeVisible()

  const initialTitle = await muteButton.getAttribute('title')
  expect(initialTitle).toMatch(/mute/i)

  // Press 'm' — should toggle mute state.
  await page.keyboard.press('m')
  const newTitle = await page.getByRole('button', { name: /[Uu]nmute/ }).getAttribute('title')
  expect(newTitle).toMatch(/unmute/i)

  // Press 'm' again — should toggle back.
  await page.keyboard.press('m')
  await expect(page.getByRole('button', { name: /^mute$/i })).toBeVisible()
})
