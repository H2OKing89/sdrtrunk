// @vitest-environment jsdom
import { afterAll, afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import type { ReactNode } from 'react'
import { ErrorBoundary } from './ErrorBoundary'

// Suppress the expected React error-boundary console output so test output stays clean.
const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {})

function ThrowingChild({ shouldThrow }: { shouldThrow: boolean }): ReactNode {
  if (shouldThrow) throw new Error('child error')
  return <span>recovered</span>
}

afterEach(() => {
  cleanup()
  vi.clearAllMocks()
})

afterAll(() => {
  consoleErrorSpy.mockRestore()
})

describe('ErrorBoundary – integration', () => {
  it('renders children normally when no error is thrown', () => {
    render(
      <ErrorBoundary fallback={<p>error</p>}>
        <ThrowingChild shouldThrow={false} />
      </ErrorBoundary>,
    )
    expect(screen.getByText('recovered')).toBeTruthy()
  })

  it('renders the fallback when a child throws', () => {
    render(
      <ErrorBoundary fallback={<p>Something went wrong</p>}>
        <ThrowingChild shouldThrow />
      </ErrorBoundary>,
    )
    expect(screen.getByText('Something went wrong')).toBeTruthy()
  })

  it('clears the error state when a resetKey changes', () => {
    const { rerender } = render(
      <ErrorBoundary fallback={<p>error state</p>} resetKeys={['/old-path']}>
        <ThrowingChild shouldThrow />
      </ErrorBoundary>,
    )
    expect(screen.getByText('error state')).toBeTruthy()

    rerender(
      <ErrorBoundary fallback={<p>error state</p>} resetKeys={['/new-path']}>
        <ThrowingChild shouldThrow={false} />
      </ErrorBoundary>,
    )
    expect(screen.queryByText('error state')).toBeNull()
    expect(screen.getByText('recovered')).toBeTruthy()
  })

  it('stays in error state when resetKeys are unchanged', () => {
    const { rerender } = render(
      <ErrorBoundary fallback={<p>error state</p>} resetKeys={['/same']}>
        <ThrowingChild shouldThrow />
      </ErrorBoundary>,
    )
    expect(screen.getByText('error state')).toBeTruthy()

    rerender(
      <ErrorBoundary fallback={<p>error state</p>} resetKeys={['/same']}>
        <ThrowingChild shouldThrow={false} />
      </ErrorBoundary>,
    )
    expect(screen.getByText('error state')).toBeTruthy()
  })
})
