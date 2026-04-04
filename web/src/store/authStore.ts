import { create } from 'zustand'

interface AuthState {
  isAuthenticated: boolean
  username: string | null
  // Phase 7: JWT Bearer token stored in module memory only — never written to
  // sessionStorage or localStorage.  A page reload requires re-login.
  accessToken: string | null
  setAccessToken: (token: string, expiresIn: number, username: string) => void
  logout: () => void
}

export const useAuthStore = create<AuthState>((set) => ({
  isAuthenticated: false,
  username: null,
  accessToken: null,

  setAccessToken: (token, _expiresIn, username) => {
    set({ isAuthenticated: true, username, accessToken: token })
  },

  logout: () => {
    set({ isAuthenticated: false, username: null, accessToken: null })
  },
}))
