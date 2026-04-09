import { NavLink } from 'react-router-dom'

const TABS = [
  { to: '/playlists',                    label: 'Playlists',        end: true  },
  { to: '/channels',                     label: 'Channels',         end: false },
  { to: '/aliases',                      label: 'Aliases',          end: false },
  { to: '/channel-maps',                 label: 'Channel Maps',     end: true  },
  { to: '/broadcasts',                   label: 'Streaming',        end: true  },
  { to: '/integrations/radioreference',  label: 'Radio Reference',  end: true  },
]

export function PlaylistEditorTabs() {
  return (
    <div className="border-b border-gray-700 mb-1">
      <nav className="-mb-px flex gap-0" aria-label="Playlist Editor sections">
        {TABS.map(tab => (
          <NavLink
            key={tab.to}
            to={tab.to}
            end={tab.end}
            className={({ isActive }) =>
              `px-4 py-2 text-sm font-medium border-b-2 transition-colors whitespace-nowrap ${
                isActive
                  ? 'border-blue-500 text-white'
                  : 'border-transparent text-gray-400 hover:text-white hover:border-gray-500'
              }`
            }
          >
            {tab.label}
          </NavLink>
        ))}
      </nav>
    </div>
  )
}
