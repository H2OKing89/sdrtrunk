import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

const backendPort = process.env.SDRTRUNK_BACKEND_PORT ?? '8080'
const tlsEnabled = (process.env.SDRTRUNK_BACKEND_TLS ?? '').toLowerCase() === 'true'
const httpProtocol = tlsEnabled ? 'https' : 'http'
const wsProtocol = tlsEnabled ? 'wss' : 'ws'

// https://vite.dev/config/
export default defineConfig({
  plugins: [tailwindcss(), react()],
  test: {
    exclude: ['e2e/**', 'node_modules/**'],
  },
  server: {
    proxy: {
      '/api': {
        target: `${httpProtocol}://localhost:${backendPort}`,
        changeOrigin: true,
        secure: false,
      },
      '/ws': {
        target: `${wsProtocol}://localhost:${backendPort}`,
        ws: true,
        changeOrigin: true,
        secure: false,
      },
    },
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
  },
})
