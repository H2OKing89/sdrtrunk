import path from 'node:path'
import process from 'node:process'
import { mkdir, readFile, writeFile } from 'node:fs/promises'

const args = process.argv.slice(2)
const isMinified = args.includes('--minify')
const outputFlagIndex = args.indexOf('--output')
const outputPath = outputFlagIndex >= 0 ? args[outputFlagIndex + 1] : 'specs/openapi.json'

if (outputFlagIndex >= 0 && (!outputPath || !outputPath.trim() || outputPath.startsWith('--'))) {
  throw new Error('Missing value for --output')
}

const inputPath = 'specs/openapi.json'
const raw = await readFile(inputPath, 'utf8')
let spec

try {
  spec = JSON.parse(raw)
} catch (error) {
  const message = error instanceof Error ? error.message : String(error)
  throw new Error(`Failed to parse JSON for ${inputPath}: ${message}`)
}

const serializedSpec = isMinified ? JSON.stringify(spec) : JSON.stringify(spec, null, 2)
const content = `${serializedSpec}\n`

await mkdir(path.dirname(outputPath), { recursive: true })
await writeFile(outputPath, content, 'utf8')
