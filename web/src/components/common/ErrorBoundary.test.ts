import { describe, expect, it } from 'vitest'
import type { ReactNode } from 'react'
import { ErrorBoundary } from './ErrorBoundary'

describe('ErrorBoundary', () => {
  it('captures an error in derived state', () => {
    const error = new Error('boom')

    expect(ErrorBoundary.getDerivedStateFromError(error)).toEqual({
      hasError: true,
      error,
    })
  })

  it('resets when resetKeys change after an error', () => {
    const result = ErrorBoundary.getDerivedStateFromProps(
      { children: null as ReactNode, resetKeys: ['/monitoring/events'] },
      { hasError: true, error: new Error('boom'), retryCount: 1, prevResetKeys: ['/dashboard'] },
    )

    expect(result).toEqual({
      hasError: false,
      error: null,
      retryCount: 0,
      prevResetKeys: ['/monitoring/events'],
    })
  })

  it('does not reset when resetKeys are unchanged during an error state', () => {
    const result = ErrorBoundary.getDerivedStateFromProps(
      { children: null as ReactNode, resetKeys: ['/dashboard'] },
      { hasError: true, error: new Error('boom'), retryCount: 1, prevResetKeys: ['/dashboard'] },
    )

    expect(result).toBeNull()
  })
})