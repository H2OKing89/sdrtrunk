import { defineConfig } from '@hey-api/openapi-ts'

export default defineConfig({
  // Always generate from the tracked spec. Refresh `specs/openapi.json` first via
  // `OPENAPI_INPUT=http://127.0.0.1:18080/api/v1/openapi.json npm run generate-api`
  // or point OPENAPI_INPUT at another readable spec file.
  input: './specs/openapi.json',
  output: 'src/api/generated',
  plugins: [
    '@hey-api/client-axios',
    '@tanstack/react-query',
  ],
})
