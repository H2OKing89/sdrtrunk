import { useEffect, type ReactNode } from 'react'
import { NavLink } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'
import { useStompStore } from '../store/stompStore'
import { AudioPlayer } from './audio/AudioPlayer'

interface NavItem {
  to: string
  label: string
  end?: boolean
}

interface NavSection {
  title: string
  items: NavItem[]
}

const navSections: NavSection[] = [
  {
    title: 'Monitoring',
    items: [
      { to: '/dashboard', label: 'Dashboard' },
      { to: '/monitoring', label: 'Monitoring', end: true },
      { to: '/monitoring/events', label: 'Event History' },
      { to: '/tuners', label: 'Tuners' },
      { to: '/spectrum', label: 'Spectrum' },
      { to: '/map', label: 'Map' },
    ],
  },
  {
    title: 'Configuration',
    items: [
      { to: '/channels', label: 'Channels' },
      { to: '/aliases', label: 'Aliases' },
      { to: '/channel-maps', label: 'Channel Maps' },
      { to: '/broadcasts', label: 'Broadcasts' },
      { to: '/playlists', label: 'Playlists' },
    ],
  },
  {
    title: 'Assets',
    items: [
      { to: '/recordings', label: 'Recordings' },
      { to: '/icons', label: 'Icons' },
    ],
  },
  {
    title: 'Integrations',
    items: [
      { to: '/integrations/radioreference', label: 'RadioReference' },
    ],
  },
  {
    title: 'System',
    items: [
      { to: '/settings', label: 'Settings' },
      { to: '/diagnostics', label: 'Diagnostics' },
    ],
  },
]

export function AppShell({ children }: { children: ReactNode }) {
  const logout = useAuthStore(s => s.logout)
  const username = useAuthStore(s => s.username)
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
              aria-live="polite"
              aria-atomic="true"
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

        <nav className="flex-1 overflow-y-auto p-3">
          <div className="space-y-5">
            {navSections.map(section => (
              <div key={section.title}>
                <div className="mb-2 px-3 text-[11px] font-semibold uppercase tracking-[0.16em] text-gray-500">
                  {section.title}
                </div>
                <div className="space-y-1">
                  {section.items.map(item => (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.end}
                      className={({ isActive }) =>
                        `block rounded px-3 py-2 text-sm font-medium transition-colors ` +
                        (isActive
                          ? 'bg-blue-600 text-white'
                          : 'text-gray-400 hover:bg-gray-800 hover:text-white')
                      }
                    >
                      {item.label}
                    </NavLink>
                  ))}
                </div>
              </div>
            ))}
          </div>
        </nav>

        <div className="p-4 border-t border-gray-800 text-xs text-gray-500">
          <div className="mb-1">{username ?? 'Guest'}</div>
          <button
            onClick={logout}
            disabled={!username}
            aria-label="Sign out"
            aria-disabled={!username}
            className={`transition-colors ${
              username
                ? 'text-gray-400 hover:text-white'
                : 'text-gray-600 cursor-not-allowed'
            }`}
          >
            Sign out
          </button>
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
