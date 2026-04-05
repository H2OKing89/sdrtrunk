import { create } from 'zustand'

interface AuthState {
  isAuthenticated: boolean
  username: string | null
  // Phase 7: JWT Bearer token stored in module memory only — never written to
  // sessionStorage or localStorage.  A page reload requires re-login.
  accessToken: string | null
  expiresAt: number | null
  setAccessToken: (token: string, expiresIn: number, username: string) => void
  logout: () => void
}

let authExpiryTimer: ReturnType<typeof setTimeout> | null = null

function clearAuthExpiryTimer() {
  if (authExpiryTimer !== null) {
    clearTimeout(authExpiryTimer)
    authExpiryTimer = null
  }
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
    authExpiryTimer = setTimeout(() => {
      useAuthStore.getState().logout()
    }, Math.max(0, expiresInSeconds * 1_000))

    set({ isAuthenticated: true, username, accessToken: token, expiresAt })
  },

  logout: () => {
    clearAuthExpiryTimer()
    set({ isAuthenticated: false, username: null, accessToken: null, expiresAt: null })
  },
}))
