import { useEffect, useState, type ReactNode } from 'react'
import { NavLink } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'
import { useStompStore } from '../store/stompStore'
import { useNotificationsStore } from '../store/notificationsStore'
import { useKeyboardShortcuts } from '../hooks/useKeyboardShortcuts'
import { useCallNotifications } from '../hooks/useCallNotifications'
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

function getCollapsedNavLabel(label: string) {
  const initials = label
    .split(/\s+/)
    .filter(Boolean)
    .map(segment => segment[0])
    .join('')

  return (initials || label.slice(0, 2)).slice(0, 2).toUpperCase()
}

export function AppShell({ children }: { children: ReactNode }) {
  const logout = useAuthStore(s => s.logout)
  const username = useAuthStore(s => s.username)
  const connect = useStompStore(s => s.connect)
  const disconnect = useStompStore(s => s.disconnect)
  const connected = useStompStore(s => s.connected)
  const notificationsEnabled = useNotificationsStore(s => s.enabled)
  const [sidebarOpen, setSidebarOpen] = useState(true)

  useEffect(() => {
    connect()
    return () => disconnect()
  }, [connect, disconnect])

  useKeyboardShortcuts()
  useCallNotifications(notificationsEnabled)

  return (
    <div className="flex h-screen flex-col">
      <div className="flex flex-1 min-h-0">
        {/* Sidebar */}
        <aside
          className={`shrink-0 bg-gray-900 border-r border-gray-800 flex flex-col transition-all duration-200 ${
            sidebarOpen ? 'w-52' : 'w-12'
          }`}
        >
        <div className={`p-3 border-b border-gray-800 ${sidebarOpen ? 'px-4' : 'px-2'}`}>
          <div className="flex items-center justify-between gap-2">
            {sidebarOpen && (
              <div>
                <span className="font-bold text-lg text-blue-400">sdrtrunk</span>
                <span className="text-xs text-gray-500 block">Web Console</span>
              </div>
            )}
            <div className={`flex items-center gap-2 ${sidebarOpen ? '' : 'flex-col w-full'}`}>
              {sidebarOpen && (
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
              )}
              <button
                onClick={() => setSidebarOpen(o => !o)}
                aria-label={sidebarOpen ? 'Collapse sidebar' : 'Expand sidebar'}
                title={sidebarOpen ? 'Collapse sidebar' : 'Expand sidebar'}
                className="p-1 rounded text-gray-400 hover:text-white hover:bg-gray-800 transition-colors"
              >
                {sidebarOpen ? (
                  <svg viewBox="0 0 20 20" className="w-4 h-4 fill-current">
                    <path d="M12.293 4.293a1 1 0 011.414 1.414L9.414 10l4.293 4.293a1 1 0 01-1.414 1.414l-5-5a1 1 0 010-1.414l5-5z" />
                  </svg>
                ) : (
                  <svg viewBox="0 0 20 20" className="w-4 h-4 fill-current">
                    <path d="M7.707 4.293a1 1 0 00-1.414 1.414L10.586 10l-4.293 4.293a1 1 0 001.414 1.414l5-5a1 1 0 000-1.414l-5-5z" />
                  </svg>
                )}
              </button>
            </div>
          </div>
        </div>

        <nav className="flex-1 overflow-y-auto p-2">
          {sidebarOpen ? (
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
          ) : (
            // Collapsed: show only the first letter of each item as a nav dot
            <div className="space-y-1 flex flex-col items-center pt-1">
              {navSections.flatMap(section =>
                section.items.map(item => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    title={item.label}
                    aria-label={item.label}
                    className={({ isActive }) =>
                      `w-8 h-8 rounded flex items-center justify-center text-xs font-bold transition-colors ` +
                      (isActive
                        ? 'bg-blue-600 text-white'
                        : 'text-gray-500 hover:bg-gray-800 hover:text-white')
                    }
                  >
                    {getCollapsedNavLabel(item.label)}
                  </NavLink>
                )),
              )}
            </div>
          )}
        </nav>

        <div className={`border-t border-gray-800 text-xs text-gray-500 ${sidebarOpen ? 'p-4' : 'p-2 flex flex-col items-center'}`}>
          {sidebarOpen && <div className="mb-1">{username ?? 'Guest'}</div>}
          <button
            onClick={logout}
            disabled={!username}
            aria-label="Sign out"
            aria-disabled={!username}
            title="Sign out"
            className={`transition-colors ${
              username
                ? 'text-gray-400 hover:text-white'
                : 'text-gray-600 cursor-not-allowed'
            }`}
          >
            {sidebarOpen ? 'Sign out' : (
              <svg viewBox="0 0 20 20" className="w-4 h-4 fill-current">
                <path d="M3 3a1 1 0 011-1h6a1 1 0 010 2H5v12h5a1 1 0 010 2H4a1 1 0 01-1-1V3zm11.293 3.293a1 1 0 011.414 0l3 3a1 1 0 010 1.414l-3 3a1 1 0 01-1.414-1.414L15.586 11H9a1 1 0 010-2h6.586l-1.293-1.293a1 1 0 010-1.414z" />
              </svg>
            )}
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
