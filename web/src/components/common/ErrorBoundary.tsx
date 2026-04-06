import { Component, type ErrorInfo, type ReactNode } from 'react'

interface Props {
  children: ReactNode
  fallback?: ReactNode | ((props: { error: Error | null; reset: () => void; retryCount: number }) => ReactNode)
  /** When any element in this array changes, the boundary automatically clears its error state. */
  resetKeys?: unknown[]
}

interface State {
  hasError: boolean
  error: Error | null
  retryCount: number
  /** Snapshot of props.resetKeys taken when the error was captured (or at last reset). */
  prevResetKeys: unknown[] | undefined
}

export class ErrorBoundary extends Component<Props, State> {
  constructor(props: Props) {
    super(props)
    this.state = { hasError: false, error: null, retryCount: 0, prevResetKeys: props.resetKeys }
  }

  static getDerivedStateFromError(error: Error): Partial<State> {
    return { hasError: true, error }
  }

  static getDerivedStateFromProps(props: Props, state: State): Partial<State> | null {
    if (state.hasError && props.resetKeys) {
      const prev = state.prevResetKeys
      const keysChanged =
        !prev ||
        prev.length !== props.resetKeys.length ||
        props.resetKeys.some((k, i) => k !== prev[i])
      if (keysChanged) {
        return { hasError: false, error: null, retryCount: 0, prevResetKeys: props.resetKeys }
      }
    }
    // Keep prevResetKeys in sync when not in error state, but skip the update when the
    // value is already identical to avoid unnecessary re-renders on every prop cycle.
    if (!state.hasError) {
      const prev = state.prevResetKeys
      if (prev === props.resetKeys) return null
      if (
        prev &&
        props.resetKeys &&
        prev.length === props.resetKeys.length &&
        props.resetKeys.every((k, i) => k === prev[i])
      ) {
        return null
      }
      return { prevResetKeys: props.resetKeys }
    }
    return null
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('ErrorBoundary caught an unhandled error:', error, info)
  }

  private handleReset = () => {
    this.setState((previousState) => ({
      hasError: false,
      error: null,
      retryCount: previousState.retryCount + 1,
      prevResetKeys: this.props.resetKeys,
    }))
  }

  render() {
    if (this.state.hasError) {
      if (this.props.fallback) {
        if (typeof this.props.fallback === 'function') {
          return this.props.fallback({
            error: this.state.error,
            reset: this.handleReset,
            retryCount: this.state.retryCount,
          })
        }

        return this.props.fallback
      }

      const retryDisabled = this.state.retryCount >= 2

      return (
        <div role="alert" className="flex min-h-screen flex-col items-center justify-center gap-4 p-8 text-center">
          <div className="text-red-400 text-lg font-semibold">Something went wrong</div>
          <div className="max-w-md break-all font-mono text-sm text-gray-400">
            {!import.meta.env.PROD
              ? (this.state.error?.message ?? 'An unexpected error occurred.')
              : 'An unexpected error occurred.'}
          </div>
          <div className="flex gap-2">
            <button
              onClick={this.handleReset}
              disabled={retryDisabled}
              className="rounded-md bg-blue-700 px-4 py-2 text-sm text-white hover:bg-blue-600 disabled:cursor-not-allowed disabled:opacity-50"
            >
              Try again
            </button>
            <button
              onClick={() => window.location.reload()}
              className="rounded-md bg-gray-800 px-4 py-2 text-sm text-white hover:bg-gray-700"
            >
              Reload page
            </button>
          </div>
        </div>
      )
    }

    return this.props.children
  }
}
