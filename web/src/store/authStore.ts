import { create } from 'zustand'
import { utf8ToBase64 } from '../utils/encoding'

const AUTH_SESSION_STORAGE_KEY = 'sdrtrunk.web.basic-auth'

function readSessionAuth() {
  if (typeof window === 'undefined') {
    return {
      isAuthenticated: false,
      username: null,
      credentials: null,
    }
  }

  try {
    const raw = window.sessionStorage.getItem(AUTH_SESSION_STORAGE_KEY)
    if (!raw) {
      return {
        isAuthenticated: false,
        username: null,
        credentials: null,
      }
    }

    const parsed = JSON.parse(raw) as { username?: unknown; credentials?: unknown }
    const username = typeof parsed.username === 'string' && parsed.username.trim() ? parsed.username : null
    const credentials = typeof parsed.credentials === 'string' && parsed.credentials.trim() ? parsed.credentials : null

    if (!username || !credentials) {
      window.sessionStorage.removeItem(AUTH_SESSION_STORAGE_KEY)
      return {
        isAuthenticated: false,
        username: null,
        credentials: null,
      }
    }

    return {
      isAuthenticated: true,
      username,
      credentials,
    }
  } catch {
    window.sessionStorage.removeItem(AUTH_SESSION_STORAGE_KEY)
    return {
      isAuthenticated: false,
      username: null,
      credentials: null,
    }
  }
}

function writeSessionAuth(username: string, credentials: string) {
  if (typeof window === 'undefined') {
    return
  }

  window.sessionStorage.setItem(AUTH_SESSION_STORAGE_KEY, JSON.stringify({ username, credentials }))
}

function clearSessionAuth() {
  if (typeof window === 'undefined') {
    return
  }

  window.sessionStorage.removeItem(AUTH_SESSION_STORAGE_KEY)
}

const initialAuthState = readSessionAuth()

interface AuthState {
  isAuthenticated: boolean
  username: string | null
  // Phase 1: HTTP Basic. Keep credentials only for the current browser tab so deep links and
  // reloads work without persisting auth across browser restarts.
  credentials: string | null  // base64("user:pass") for Authorization header
  login: (username: string, password: string) => void
  logout: () => void
}

export const useAuthStore = create<AuthState>((set) => ({
  ...initialAuthState,

  login: (username, password) => {
    const credentials = utf8ToBase64(`${username}:${password}`)
    writeSessionAuth(username, credentials)
    set({ isAuthenticated: true, username, credentials })
  },

  logout: () => {
    clearSessionAuth()
    set({ isAuthenticated: false, username: null, credentials: null })
  },
}))
