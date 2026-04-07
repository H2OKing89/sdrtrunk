import { fileURLToPath } from 'node:url'
import { defineConfig, devices } from '@playwright/test'

const repoRoot = fileURLToPath(new URL('..', import.meta.url))
const baseURL = process.env.PLAYWRIGHT_BASE_URL ?? 'http://127.0.0.1:18080'
const shouldManageServer = process.env.PLAYWRIGHT_NO_WEBSERVER !== 'true'
const baseUrlPort = new URL(baseURL).port || '18080'
const javaToolOptions = [process.env.JAVA_TOOL_OPTIONS, '-Djava.awt.headless=true']
  .filter(Boolean)
  .join(' ')

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  timeout: 60_000,
  expect: {
    timeout: 15_000,
  },
  reporter: 'list',
  use: {
    baseURL,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],
  webServer: shouldManageServer
    ? {
        command: `./gradlew run -Psdrtrunk.web.enabled=true -Psdrtrunk.web.auth.enabled=true -Psdrtrunk.web.port=${baseUrlPort}`,
        cwd: repoRoot,
        url: `${baseURL}/login`,
        reuseExistingServer: !process.env.CI,
        timeout: 600_000,
        stdout: 'pipe',
        stderr: 'pipe',
        env: {
          ...process.env,
          // Test-only default credentials — must never be used in production or staging.
          // Set SDRTRUNK_WEB_USERNAME / SDRTRUNK_WEB_PASSWORD env vars for any non-isolated run.
          SDRTRUNK_WEB_USERNAME: process.env.SDRTRUNK_WEB_USERNAME ?? 'tester',
          SDRTRUNK_WEB_PASSWORD: process.env.SDRTRUNK_WEB_PASSWORD ?? 'test-pass',
          JAVA_TOOL_OPTIONS: javaToolOptions,
        },
      }
    : undefined,
})