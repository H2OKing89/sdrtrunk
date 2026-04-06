import { Suspense, lazy } from 'react'
import {
  Navigate,
  Outlet,
  Route,
  RouterProvider,
  createBrowserRouter,
  createRoutesFromElements,
  useLocation,
} from 'react-router-dom'
import { AppShell } from './components/AppShell'
import { ErrorBoundary } from './components/common/ErrorBoundary'
import { useAuthStore } from './store/authStore'
import { resolveAuthenticatedRedirectTarget, resolveLoginRedirectTarget } from './utils/authRouting'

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
const EventTable = lazy(() => import('./pages/EventTable').then(module => ({ default: module.EventTable })))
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
  const redirectTarget = resolveLoginRedirectTarget(location.pathname, location.search, location.hash)

  return <Navigate to={`/login?redirect=${encodeURIComponent(redirectTarget)}`} replace />
}

function AuthenticatedLoginRedirect() {
  const location = useLocation()
  const redirectTarget = resolveAuthenticatedRedirectTarget(location.search)

  return <Navigate to={redirectTarget} replace />
}

const fallback = (
  <div className="flex min-h-screen items-center justify-center text-sm text-gray-400">
    Loading…
  </div>
)

function ProtectedAppLayout() {
  const isAuthenticated = useAuthStore(s => s.isAuthenticated)
  const { pathname } = useLocation()

  if (!isAuthenticated) {
    return <LoginRedirect />
  }

  return (
    <AppShell>
      <ErrorBoundary resetKeys={[pathname]}>
        <Suspense fallback={fallback}>
          <Outlet />
        </Suspense>
      </ErrorBoundary>
    </AppShell>
  )
}

function PublicLoginRoute() {
  const isAuthenticated = useAuthStore(s => s.isAuthenticated)

  if (isAuthenticated) {
    return <AuthenticatedLoginRedirect />
  }

  return (
    <ErrorBoundary>
      <Suspense fallback={fallback}>
        <Login />
      </Suspense>
    </ErrorBoundary>
  )
}

const router = createBrowserRouter(
  createRoutesFromElements(
    <>
      <Route path="/login" element={<PublicLoginRoute />} />
      <Route element={<ProtectedAppLayout />}>
        <Route path="/" element={<Navigate to="/dashboard" replace />} />
        <Route path="/dashboard" element={<Dashboard />} />
        <Route path="/monitoring" element={<NowPlaying />} />
        <Route path="/monitoring/events" element={<EventTable />} />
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
        <Route path="*" element={<NotFound />} />
      </Route>
    </>,
  ),
)

export default function App() {
  return <RouterProvider router={router} />
}
