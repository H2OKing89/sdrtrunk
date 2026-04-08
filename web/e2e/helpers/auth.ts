import { expect, type Page } from '@playwright/test'

const env = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env
const username = env?.SDRTRUNK_WEB_USERNAME ?? 'tester'
const password = env?.SDRTRUNK_WEB_PASSWORD ?? 'test-pass'

export function escapeRegex(value: string) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

export async function signIn(page: Page, redirectTo: string) {
  await page.goto(redirectTo)
  await expect(page).toHaveURL(/\/login/)

  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page).toHaveURL(new RegExp(`${escapeRegex(redirectTo)}$`))
}