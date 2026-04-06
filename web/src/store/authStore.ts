import { create } from 'zustand'

interface AuthState {
  isAuthenticated: boolean
  username: string | null
  // Access token is kept in module memory only and is never written to browser
  // storage. A full page reload loses the token and returns the UI to login.
  accessToken: string | null
  expiresAt: number | null
  setAccessToken: (token: string, expiresIn: number, username: string) => void
  logout: () => void
}

let authExpiryTimer: ReturnType<typeof setTimeout> | null = null
const MAX_TIMEOUT_MS = 2_147_483_647

function clearAuthExpiryTimer() {
  if (authExpiryTimer !== null) {
    clearTimeout(authExpiryTimer)
    authExpiryTimer = null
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

export const useAuthStore = create<AuthState>((set) => ({
  isAuthenticated: false,
  username: null,
  accessToken: null,
  expiresAt: null,

  setAccessToken: (token, expiresIn, username) => {
    clearAuthExpiryTimer()

    const expiresInSeconds = Number.isFinite(expiresIn) ? Math.max(0, expiresIn) : 0
    if (expiresInSeconds <= 0) {
      set({ isAuthenticated: false, username: null, accessToken: null, expiresAt: null })
      return
    }

    const expiresAt = Date.now() + expiresInSeconds * 1_000

    // TODO: replace auto-logout with proactive refresh before expiry once token lifecycle policy is finalized.
    scheduleAuthExpiry(expiresAt)

    set({ isAuthenticated: true, username, accessToken: token, expiresAt })
  },

  logout: () => {
    clearAuthExpiryTimer()
    set({ isAuthenticated: false, username: null, accessToken: null, expiresAt: null })
  },
}))
