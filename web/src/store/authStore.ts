import { create } from 'zustand'

function toBase64(str: string): string {
  return btoa(
    new TextEncoder().encode(str).reduce(
      (acc, byte) => acc + String.fromCharCode(byte), ''
    )
  )
}

interface AuthState {
  isAuthenticated: boolean
  username: string | null
  // Phase 1: HTTP Basic. The credentials are kept in memory only — never localStorage.
  credentials: string | null  // base64("user:pass") for Authorization header
  login: (username: string, password: string) => void
  logout: () => void
}

export const useAuthStore = create<AuthState>((set) => ({
  isAuthenticated: false,
  username: null,
  credentials: null,

  login: (username, password) => {
    const credentials = toBase64(`${username}:${password}`)
    set({ isAuthenticated: true, username, credentials })
  },

  logout: () => {
    set({ isAuthenticated: false, username: null, credentials: null })
  },
}))
