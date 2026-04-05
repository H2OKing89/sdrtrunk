import { Suspense, lazy } from 'react'
import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom'
import { AppShell } from './components/AppShell'
import { ErrorBoundary } from './components/common/ErrorBoundary'
import { useAuthStore } from './store/authStore'
import { sanitizeRedirectPath } from './utils/routing'

const Dashboard = lazy(() => import('./pages/Dashboard').then(module => ({ default: module.Dashboard })))
const ChannelList = lazy(() => import('./pages/ChannelList').then(module => ({ default: module.ChannelList })))
const ChannelDetail = lazy(() => import('./pages/ChannelDetail').then(module => ({ default: module.ChannelDetail })))
const TunerList = lazy(() => import('./pages/TunerList').then(module => ({ default: module.TunerList })))
const MapView = lazy(() => import('./pages/MapView').then(module => ({ default: module.MapView })))
const AliasList = lazy(() => import('./pages/AliasList').then(module => ({ default: module.AliasList })))
const ChannelMaps = lazy(() => import('./pages/ChannelMaps').then(module => ({ default: module.ChannelMaps })))
const Broadcasts = lazy(() => import('./pages/Broadcasts').then(module => ({ default: module.Broadcasts })))
const Diagnostics = lazy(() => import('./pages/Diagnostics').then(module => ({ default: module.Diagnostics })))
const NowPlaying = lazy(() => import('./pages/NowPlaying').then(module => ({ default: module.NowPlaying })))
const Login = lazy(() => import('./pages/Login').then(module => ({ default: module.Login })))
const NotFound = lazy(() => import('./pages/NotFound').then(module => ({ default: module.NotFound })))
const PlaylistManager = lazy(() => import('./pages/PlaylistManager').then(module => ({ default: module.PlaylistManager })))
const IconManager = lazy(() => import('./pages/IconManager').then(module => ({ default: module.IconManager })))
const Settings = lazy(() => import('./pages/Settings').then(module => ({ default: module.Settings })))
const SpectrumView = lazy(() => import('./pages/SpectrumView').then(module => ({ default: module.SpectrumView })))
const RecordingList = lazy(() => import('./pages/RecordingList').then(module => ({ default: module.RecordingList })))
const MessageRecordingViewer = lazy(() => import('./pages/MessageRecordingViewer').then(module => ({ default: module.MessageRecordingViewer })))
const RadioReference = lazy(() => import('./pages/RadioReference').then(module => ({ default: module.RadioReference })))

function LoginRedirect() {
  const location = useLocation()
  const attemptedPath = `${location.pathname}${location.search}${location.hash}`
  const redirectTarget = sanitizeRedirectPath(attemptedPath === '/login' ? null : attemptedPath)

  return <Navigate to={`/login?redirect=${encodeURIComponent(redirectTarget)}`} replace />
}

function AuthenticatedLoginRedirect() {
  const location = useLocation()
  const params = new URLSearchParams(location.search)
  const redirectTarget = sanitizeRedirectPath(params.get('redirect'))

  return <Navigate to={redirectTarget} replace />
}

export default function App() {
  const isAuthenticated = useAuthStore(s => s.isAuthenticated)
  const fallback = (
    <div className="flex min-h-screen items-center justify-center text-sm text-gray-400">
      Loading…
    </div>
  )

  return (
    <BrowserRouter>
      {isAuthenticated ? (
        <AppShell>
          <ErrorBoundary>
            <Suspense fallback={fallback}>
              <Routes>
                <Route path="/" element={<Navigate to="/dashboard" replace />} />
                <Route path="/dashboard" element={<Dashboard />} />
                <Route path="/monitoring" element={<NowPlaying />} />
                <Route path="/channels" element={<ChannelList />} />
                <Route path="/channels/:id" element={<ChannelDetail />} />
                <Route path="/tuners" element={<TunerList />} />
                <Route path="/map" element={<MapView />} />
                <Route path="/aliases" element={<AliasList />} />
                <Route path="/aliases/:listName" element={<AliasList />} />
                <Route path="/channel-maps" element={<ChannelMaps />} />
                <Route path="/broadcasts" element={<Broadcasts />} />
                <Route path="/playlists" element={<PlaylistManager />} />
                <Route path="/icons" element={<IconManager />} />
                <Route path="/integrations/radioreference" element={<RadioReference />} />
                <Route path="/settings" element={<Settings />} />
                <Route path="/settings/:section" element={<Settings />} />
                <Route path="/spectrum" element={<SpectrumView />} />
                <Route path="/spectrum/:tunerId" element={<SpectrumView />} />
                <Route path="/diagnostics" element={<Diagnostics />} />
                <Route path="/recordings" element={<RecordingList />} />
                <Route path="/recordings/viewer" element={<MessageRecordingViewer />} />
                <Route path="/login" element={<AuthenticatedLoginRedirect />} />
                <Route path="*" element={<NotFound />} />
              </Routes>
            </Suspense>
          </ErrorBoundary>
        </AppShell>
      ) : (
        <ErrorBoundary>
          <Suspense fallback={fallback}>
            <Routes>
              <Route path="/login" element={<Login />} />
              <Route path="*" element={<LoginRedirect />} />
            </Routes>
          </Suspense>
        </ErrorBoundary>
      )}
    </BrowserRouter>
  )
}
