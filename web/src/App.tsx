import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { AppShell } from './components/AppShell'
import { Dashboard } from './pages/Dashboard'
import { ChannelList } from './pages/ChannelList'
import { TunerList } from './pages/TunerList'
import { AliasList } from './pages/AliasList'
import { Diagnostics } from './pages/Diagnostics'
import { Login } from './pages/Login'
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
            <Route path="/channels" element={<ChannelList />} />
            <Route path="/channels/:id" element={<ChannelList />} />
            <Route path="/tuners" element={<TunerList />} />
            <Route path="/aliases" element={<AliasList />} />
            <Route path="/aliases/:listName" element={<AliasList />} />
            <Route path="/diagnostics" element={<Diagnostics />} />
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
