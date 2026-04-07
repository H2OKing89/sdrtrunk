import { create } from 'zustand'
import { authApi } from '../api/client'

interface AuthState {
  isAuthenticated: boolean
  username: string | null
  // Access token is kept in module memory only and is never written to browser
  // storage. A full page reload loses the token and returns the UI to login.
  accessToken: string | null
  expiresAt: number | null
  setAccessToken: (token: string, expiresIn: number, username?: string | null) => void
  logout: () => void
}

let authExpiryTimer: ReturnType<typeof setTimeout> | null = null
let authRefreshTimer: ReturnType<typeof setTimeout> | null = null
let proactiveRefreshInFlight = false
const MAX_TIMEOUT_MS = 2_147_483_647

function clearAuthExpiryTimer() {
  if (authExpiryTimer !== null) {
    clearTimeout(authExpiryTimer)
    authExpiryTimer = null
  }
}

function clearAuthRefreshTimer() {
  if (authRefreshTimer !== null) {
    clearTimeout(authRefreshTimer)
    authRefreshTimer = null
  }
}

function scheduleAuthExpiry(expiresAt: number) {
  const scheduleNext = () => {
    const remainingMs = expiresAt - Date.now()

    if (remainingMs <= 0) {
      useAuthStore.getState().logout()
      return
    }

    authExpiryTimer = setTimeout(scheduleNext, Math.min(remainingMs, MAX_TIMEOUT_MS))
  }

  scheduleNext()
}

async function refreshAccessToken() {
  if (proactiveRefreshInFlight) return
  proactiveRefreshInFlight = true
  try {
    const { username } = useAuthStore.getState()
    const { accessToken, expiresIn } = await authApi.refresh()
    useAuthStore.getState().setAccessToken(accessToken, expiresIn, username)
  } catch (err) {
    console.warn('authStore: proactive token refresh failed; logging out', err)
    clearAuthExpiryTimer()
    clearAuthRefreshTimer()
    useAuthStore.getState().logout()
  } finally {
    proactiveRefreshInFlight = false
  }
}

function scheduleAuthRefresh(expiresInMs: number) {
  clearAuthRefreshTimer()
  // Refresh at 90% of token lifetime (10% window before expiry).
  const refreshAt = Date.now() + expiresInMs * 0.9
  const scheduleNext = () => {
    const remainingMs = refreshAt - Date.now()
    if (remainingMs <= 0) {
      void refreshAccessToken()
      return
    }
    authRefreshTimer = setTimeout(scheduleNext, Math.min(remainingMs, MAX_TIMEOUT_MS))
  }
  scheduleNext()
}

export const useAuthStore = create<AuthState>((set) => ({
  isAuthenticated: false,
  username: null,
  accessToken: null,
  expiresAt: null,

  setAccessToken: (token, expiresIn, username) => {
    clearAuthExpiryTimer()
    clearAuthRefreshTimer()

    const expiresInSeconds = Number.isFinite(expiresIn) ? Math.max(0, expiresIn) : 0
    if (expiresInSeconds <= 0) {
      set({ isAuthenticated: false, username: null, accessToken: null, expiresAt: null })
      return
    }

    const expiresAt = Date.now() + expiresInSeconds * 1_000

    scheduleAuthExpiry(expiresAt)
    scheduleAuthRefresh(expiresInSeconds * 1_000)

    const normalizedUsername = typeof username === 'string' && username.trim() ? username : null

    set((state) => ({
      isAuthenticated: true,
      username: normalizedUsername ?? state.username,
      accessToken: token,
      expiresAt,
    }))
  },

  logout: () => {
    clearAuthExpiryTimer()
    clearAuthRefreshTimer()
    // Revoke the httpOnly refresh cookie server-side; ignore failures (already expired, network error, etc.)
    void authApi.logout().catch(() => {})
    set({ isAuthenticated: false, username: null, accessToken: null, expiresAt: null })
  },
}))
