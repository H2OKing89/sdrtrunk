import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { AppShell } from './components/AppShell'
import { Dashboard } from './pages/Dashboard'
import { ChannelList } from './pages/ChannelList'
import { ChannelDetail } from './pages/ChannelDetail'
import { TunerList } from './pages/TunerList'
import { AliasList } from './pages/AliasList'
import { ChannelMaps } from './pages/ChannelMaps'
import { Broadcasts } from './pages/Broadcasts'
import { Diagnostics } from './pages/Diagnostics'
import { NowPlaying } from './pages/NowPlaying'
import { Login } from './pages/Login'
import { PlaylistManager } from './pages/PlaylistManager'
import { IconManager } from './pages/IconManager'
import { Settings } from './pages/Settings'
import { SpectrumView } from './pages/SpectrumView'
import { RecordingList } from './pages/RecordingList'
import { MessageRecordingViewer } from './pages/MessageRecordingViewer'
import { useAuthStore } from './store/authStore'

export default function App() {
  const isAuthenticated = useAuthStore(s => s.isAuthenticated)

  return (
    <BrowserRouter>
      {isAuthenticated ? (
        <AppShell>
          <Routes>
            <Route path="/" element={<Navigate to="/dashboard" replace />} />
            <Route path="/dashboard" element={<Dashboard />} />
            <Route path="/monitoring" element={<NowPlaying />} />
            <Route path="/channels" element={<ChannelList />} />
            <Route path="/channels/:id" element={<ChannelDetail />} />
            <Route path="/tuners" element={<TunerList />} />
            <Route path="/aliases" element={<AliasList />} />
            <Route path="/aliases/:listName" element={<AliasList />} />
            <Route path="/channel-maps" element={<ChannelMaps />} />
            <Route path="/broadcasts" element={<Broadcasts />} />
            <Route path="/playlists" element={<PlaylistManager />} />
            <Route path="/icons" element={<IconManager />} />
            <Route path="/settings" element={<Settings />} />
            <Route path="/settings/:section" element={<Settings />} />
            <Route path="/spectrum" element={<SpectrumView />} />
            <Route path="/spectrum/:tunerId" element={<SpectrumView />} />
            <Route path="/diagnostics" element={<Diagnostics />} />
            <Route path="/recordings" element={<RecordingList />} />
            <Route path="/recordings/viewer" element={<MessageRecordingViewer />} />
            <Route path="/login" element={<Navigate to="/dashboard" replace />} />
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Routes>
        </AppShell>
      ) : (
        <Routes>
          <Route path="/login" element={<Login />} />
          <Route path="*" element={<Navigate to="/login" replace />} />
        </Routes>
      )}
    </BrowserRouter>
  )
}
