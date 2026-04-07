import tsParser from '@typescript-eslint/parser'
import tsPlugin from '@typescript-eslint/eslint-plugin'
import reactHooks from 'eslint-plugin-react-hooks'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const tsconfigRootDir = import.meta.dirname ?? path.dirname(fileURLToPath(import.meta.url))

const typescriptRules = {
  ...tsPlugin.configs.recommended.rules,
  ...reactHooks.configs['recommended-latest'].rules,
  // Project-specific overrides (take precedence over recommended).
  '@typescript-eslint/no-explicit-any': 'warn',
  '@typescript-eslint/no-floating-promises': 'error',
}

function createTypescriptConfig(files, project) {
  return {
    files,
    languageOptions: {
      parser: tsParser,
      parserOptions: {
        ecmaVersion: 'latest',
        sourceType: 'module',
        ecmaFeatures: { jsx: true },
        project,
        tsconfigRootDir,
      },
    },
    plugins: {
      'react-hooks': reactHooks,
      '@typescript-eslint': tsPlugin,
    },
    rules: typescriptRules,
  }
}

export default [
  {
    ignores: ['dist/**', 'node_modules/**', 'src/api/generated/**'],
  },
  createTypescriptConfig(['src/**/*.{ts,tsx}'], ['./tsconfig.app.json']),
  createTypescriptConfig(['vite.config.ts', 'playwright.config.ts', 'e2e/**/*.ts'], ['./tsconfig.node.json']),
]
