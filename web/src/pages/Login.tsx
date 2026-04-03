import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'
import { utf8ToBase64 } from '../utils/encoding'

function sanitizeRedirectPath(path: string | null) {
  if (!path || !path.startsWith('/') || path.startsWith('//')) {
    return '/dashboard'
  }

  return path
}

export function Login() {
  const navigate = useNavigate()
  const location = useLocation()
  const login = useAuthStore(s => s.login)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)
  const redirectTarget = sanitizeRedirectPath(new URLSearchParams(location.search).get('redirect'))

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setLoading(true)

    try {
      // Attempt a real API call to validate credentials before storing them
      const credentials = utf8ToBase64(`${username}:${password}`)
      const response = await fetch('/api/v1/system/info', {
        headers: { Authorization: `Basic ${credentials}` },
      })

      if (response.status === 401) {
        setPassword('')
        setError('Invalid username or password')
        return
      }
      if (!response.ok) {
        setPassword('')
        setError(`Server error: ${response.status}`)
        return
      }

      login(username, password)
      navigate(redirectTarget, { replace: true })
    } catch {
      console.warn('Login: failed to reach sdrtrunk server')
      setPassword('')
      setError('Cannot reach sdrtrunk server — is it running?')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen flex items-center justify-center bg-gray-950">
      <div className="w-full max-w-sm">
        <div className="text-center mb-8">
          <h1 className="text-2xl font-bold text-blue-400">sdrtrunk</h1>
          <p className="text-gray-400 text-sm mt-1">Web Console</p>
        </div>

        <form
          onSubmit={handleSubmit}
          className="bg-gray-900 rounded-lg p-6 border border-gray-800 space-y-4"
        >
          <div>
            <label className="block text-sm font-medium text-gray-300 mb-1">
              Username
            </label>
            <input
              type="text"
              value={username}
              onChange={e => setUsername(e.target.value)}
              required
              autoComplete="username"
              className="w-full px-3 py-2 bg-gray-800 border border-gray-700 rounded text-white
                         focus:outline-none focus:ring-2 focus:ring-blue-500"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-300 mb-1">
              Password
            </label>
            <input
              type="password"
              value={password}
              onChange={e => setPassword(e.target.value)}
              required
              autoComplete="current-password"
              className="w-full px-3 py-2 bg-gray-800 border border-gray-700 rounded text-white
                         focus:outline-none focus:ring-2 focus:ring-blue-500"
            />
          </div>

          {error && (
            <p className="text-red-400 text-sm">{error}</p>
          )}

          <button
            type="submit"
            disabled={loading}
            className="w-full py-2 px-4 bg-blue-600 hover:bg-blue-500 disabled:opacity-50
                       rounded font-medium text-white transition-colors"
          >
            {loading ? 'Signing in…' : 'Sign In'}
          </button>
        </form>
      </div>
    </div>
  )
}
