import tsParser from '@typescript-eslint/parser'
import tsPlugin from '@typescript-eslint/eslint-plugin'
import reactHooks from 'eslint-plugin-react-hooks'

const typescriptRules = {
  'react-hooks/rules-of-hooks': 'error',
  'react-hooks/exhaustive-deps': 'warn',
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
        tsconfigRootDir: import.meta.dirname,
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
    ignores: ['dist/**', 'node_modules/**'],
  },
  createTypescriptConfig(['src/**/*.{ts,tsx}'], ['./tsconfig.app.json']),
  createTypescriptConfig(['vite.config.ts'], ['./tsconfig.node.json']),
]
