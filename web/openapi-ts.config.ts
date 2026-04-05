import { constants } from 'node:fs'
import { access } from 'node:fs/promises'

import { defineConfig } from '@hey-api/openapi-ts'

const fallbackInput = './specs/openapi.json'
const requestedInput = process.env.OPENAPI_INPUT?.trim()
const defaultInputCheckTimeoutMs = 7_000

async function canUseInput(input: string): Promise<boolean> {
  if (input.startsWith('http://') || input.startsWith('https://')) {
    const timeoutValue = Number(process.env.OPENAPI_INPUT_CHECK_TIMEOUT_MS ?? defaultInputCheckTimeoutMs)
    const timeoutMs = Number.isFinite(timeoutValue) && timeoutValue > 0
      ? timeoutValue
      : defaultInputCheckTimeoutMs
    const controller = new AbortController()
    const timer = setTimeout(() => {
      controller.abort()
    }, timeoutMs)

    try {
      const response = await fetch(input, { signal: controller.signal })
      return response.ok
    } catch (err) {
      console.error(`canUseInput: failed to fetch "${input}":`, err)
      return false
    } finally {
      clearTimeout(timer)
    }
  }

  try {
    await access(input, constants.R_OK)
    return true
  } catch (err) {
    console.error(`canUseInput: cannot read file "${input}":`, err)
    return false
  }
}

const input = requestedInput && await canUseInput(requestedInput) ? requestedInput : fallbackInput

export default defineConfig({
  // Set OPENAPI_INPUT to a live backend URL or alternate file path when generating against a different source.
  input,
  output: 'src/api/generated',
  plugins: [
    '@hey-api/client-axios',
    '@tanstack/react-query',
  ],
})