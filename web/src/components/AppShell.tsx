import { useState, useEffect, type ReactNode } from 'react'
import { NavLink } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'
import { useStompStore } from '../store/stompStore'
import { AudioPlayer } from './audio/AudioPlayer'

const navItems = [
  { to: '/dashboard', label: 'Dashboard' },
  { to: '/monitoring', label: 'Monitoring' },
  { to: '/channels', label: 'Channels' },
  { to: '/tuners', label: 'Tuners' },
  { to: '/spectrum', label: 'Spectrum' },
  { to: '/aliases', label: 'Aliases' },
  { to: '/channel-maps', label: 'Channel Maps' },
  { to: '/broadcasts', label: 'Broadcasts' },
  { to: '/playlists', label: 'Playlists' },
  { to: '/icons', label: 'Icons' },
  { to: '/recordings', label: 'Recordings' },
  { to: '/settings', label: 'Settings' },
  { to: '/diagnostics', label: 'Diagnostics' },
]

export function AppShell({ children }: { children: ReactNode }) {
  const logout = useAuthStore(s => s.logout)
  const username = useAuthStore(s => s.username)
  const [isLoggingOut, setIsLoggingOut] = useState(false)
  const [logoutError, setLogoutError] = useState<string | null>(null)
  const connect = useStompStore(s => s.connect)
  const disconnect = useStompStore(s => s.disconnect)
  const connected = useStompStore(s => s.connected)

  useEffect(() => {
    connect()
    return () => disconnect()
  }, [connect, disconnect])

  return (
    <div className="flex h-screen flex-col">
      <div className="flex flex-1 min-h-0">
        {/* Sidebar */}
        <aside className="w-52 shrink-0 bg-gray-900 border-r border-gray-800 flex flex-col">
        <div className="p-4 border-b border-gray-800">
          <div className="flex items-center justify-between gap-3">
            <div>
              <span className="font-bold text-lg text-blue-400">sdrtrunk</span>
              <span className="text-xs text-gray-500 block">Web Console</span>
            </div>
            <span
              className={`inline-flex items-center gap-1 rounded-full px-2 py-1 text-[10px] font-medium uppercase tracking-wide ${
                connected
                  ? 'bg-emerald-950 text-emerald-300 border border-emerald-800'
                  : 'bg-amber-950 text-amber-300 border border-amber-800'
              }`}
            >
              <span className={`h-1.5 w-1.5 rounded-full ${connected ? 'bg-emerald-400' : 'bg-amber-400'}`} />
              {connected ? 'Live' : 'Reconnecting'}
            </span>
          </div>
        </div>

        <nav className="flex-1 p-2 space-y-1">
          {navItems.map(item => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) =>
                `block px-3 py-2 rounded text-sm font-medium transition-colors ` +
                (isActive
                  ? 'bg-blue-600 text-white'
                  : 'text-gray-400 hover:text-white hover:bg-gray-800')
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="p-4 border-t border-gray-800 text-xs text-gray-500">
          <div className="mb-1">{username ?? 'Guest'}</div>
          <button
            onClick={async () => {
              setIsLoggingOut(true)
              setLogoutError(null)
              try {
                await logout()
              } catch (error) {
                setLogoutError(error instanceof Error ? error.message : 'Sign out failed.')
              } finally {
                setIsLoggingOut(false)
              }
            }}
            disabled={isLoggingOut}
            className="text-gray-400 hover:text-white transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {isLoggingOut ? 'Signing out…' : 'Sign out'}
          </button>
          {logoutError && <p className="mt-2 text-[11px] text-red-400">{logoutError}</p>}
        </div>
      </aside>

      {/* Main content */}
      <main className="flex-1 overflow-auto bg-gray-950 p-6">
        {children}
      </main>
    </div>
    {/* Persistent audio player — rendered outside the scrollable main area */}
    <AudioPlayer />
  </div>
  )
}
