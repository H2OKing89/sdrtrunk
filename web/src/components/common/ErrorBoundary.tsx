import { Component, type ErrorInfo, type ReactNode } from 'react'

interface Props {
  children: ReactNode
  fallback?: ReactNode
}

interface State {
  hasError: boolean
  error: Error | null
}

export class ErrorBoundary extends Component<Props, State> {
  constructor(props: Props) {
    super(props)
    this.state = { hasError: false, error: null }
  }

  static getDerivedStateFromError(error: Error): State {
    return { hasError: true, error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('ErrorBoundary caught an unhandled error:', error, info)
  }

  private handleReset = () => {
    this.setState({ hasError: false, error: null })
  }

  render() {
    if (this.state.hasError) {
      if (this.props.fallback) {
        return this.props.fallback
      }
      return (
        <div className="flex min-h-screen flex-col items-center justify-center gap-4 p-8 text-center">
          <div className="text-red-400 text-lg font-semibold">Something went wrong</div>
          <div className="max-w-md break-all font-mono text-sm text-gray-400">
            {!import.meta.env.PROD
              ? (this.state.error?.message ?? 'An unexpected error occurred.')
              : 'An unexpected error occurred.'}
          </div>
          <div className="flex gap-2">
            <button
              onClick={this.handleReset}
              className="rounded-md bg-blue-700 px-4 py-2 text-sm text-white hover:bg-blue-600"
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
