import { constants } from 'node:fs'
import { access } from 'node:fs/promises'

import { defineConfig } from '@hey-api/openapi-ts'

const fallbackInput = './specs/openapi.json'
const requestedInput = process.env.OPENAPI_INPUT?.trim()

async function canUseInput(input: string): Promise<boolean> {
  if (input.startsWith('http://') || input.startsWith('https://')) {
    try {
      const response = await fetch(input)
      return response.ok
    } catch (err) {
      console.error(`canUseInput: failed to fetch "${input}":`, err)
      return false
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