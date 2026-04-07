import path from 'node:path'
import process from 'node:process'
import { mkdir, readFile, writeFile } from 'node:fs/promises'

const args = process.argv.slice(2)
const isMinified = args.includes('--minify')
const outputFlagIndex = args.indexOf('--output')
const outputPath = outputFlagIndex >= 0 ? args[outputFlagIndex + 1] : 'specs/openapi.json'
const defaultInputPath = 'specs/openapi.json'
const requestedInput = process.env.OPENAPI_INPUT?.trim() || defaultInputPath
const defaultFetchTimeoutMs = 15_000

if (outputFlagIndex >= 0 && (!outputPath || !outputPath.trim() || outputPath.startsWith('--'))) {
  throw new Error('Missing value for --output')
}

function isHttpUrl(value) {
  return value.startsWith('http://') || value.startsWith('https://')
}

async function readRawSpec(input) {
  if (isHttpUrl(input)) {
    const timeoutValue = Number(process.env.OPENAPI_FETCH_TIMEOUT_MS ?? defaultFetchTimeoutMs)
    const timeoutMs = Number.isFinite(timeoutValue) && timeoutValue > 0 ? timeoutValue : defaultFetchTimeoutMs
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), timeoutMs)

    try {
      const response = await fetch(input, {
        headers: { Accept: 'application/json' },
        signal: controller.signal,
      })

      if (!response.ok) {
        throw new Error(`HTTP ${response.status} ${response.statusText}`)
      }

      return await response.text()
    } finally {
      clearTimeout(timer)
    }
  }

  return readFile(input, 'utf8').catch(error => {
    const message = error instanceof Error ? error.message : String(error)
    throw new Error(`Failed to read spec file "${input}": ${message}`)
  })
}

function normalizeSpec(spec) {
  return {
    ...spec,
    servers: [
      {
        url: '/',
        description: 'Runtime-relative base URL',
      },
    ],
  }
}

const raw = await readRawSpec(requestedInput)
let spec

try {
  spec = JSON.parse(raw)
} catch (error) {
  const message = error instanceof Error ? error.message : String(error)
  throw new Error(`Failed to parse JSON for ${requestedInput}: ${message}`)
}

spec = normalizeSpec(spec)

const serializedSpec = isMinified ? JSON.stringify(spec) : JSON.stringify(spec, null, 2)
const content = `${serializedSpec}\n`

await mkdir(path.dirname(outputPath), { recursive: true })
await writeFile(outputPath, content, 'utf8')
