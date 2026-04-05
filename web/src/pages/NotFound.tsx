import { Link, useLocation } from 'react-router-dom'

export function NotFound() {
  const location = useLocation()
  const attemptedPath = `${location.pathname}${location.search}${location.hash}`

  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-6 rounded-2xl border border-gray-800 bg-gray-900/70 p-8">
      <div className="space-y-2">
        <p className="text-xs font-semibold uppercase tracking-[0.25em] text-red-400">404</p>
        <h1 className="text-2xl font-bold text-white">Page not found</h1>
        <p className="text-sm text-gray-400">
          No web-console route matches this location.
        </p>
      </div>

      <div className="rounded-xl border border-gray-800 bg-gray-950/80 p-4">
        <p className="text-xs uppercase tracking-[0.2em] text-gray-500">Attempted path</p>
        <p className="mt-2 break-all font-mono text-sm text-blue-300">{attemptedPath}</p>
      </div>

      <div className="flex flex-wrap gap-3">
        <Link
          to="/dashboard"
          aria-label="Back to Dashboard"
          className="inline-flex items-center rounded-lg bg-blue-700 px-4 py-2 text-sm font-medium text-white transition hover:bg-blue-600"
        >
          Back to Dashboard
        </Link>
      </div>
    </div>
  )
}