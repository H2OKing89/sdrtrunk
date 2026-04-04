import { defineConfig } from '@hey-api/openapi-ts'

export default defineConfig({
  input: 'http://localhost:8080/api/v1/openapi.json',
  output: 'src/api/generated',
  plugins: [
    '@hey-api/client-axios',
    '@tanstack/react-query',
  ],
})