import { useQuery } from '@tanstack/react-query'
import { systemApi } from '../api/client'

export function Dashboard() {
  const { data: status, isLoading, error } = useQuery({
    queryKey: ['system', 'status'],
    queryFn: systemApi.getStatus,
    refetchInterval: 5_000,
  })

  const { data: info, isLoading: isInfoLoading } = useQuery({
    queryKey: ['system', 'info'],
    queryFn: systemApi.getInfo,
    staleTime: Infinity,
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load system status</p>

  const uptimeHours = status && Number.isFinite(status.uptimeSeconds)
    ? Math.floor(status.uptimeSeconds / 3600)
    : null
  const uptimeMins = status && Number.isFinite(status.uptimeSeconds)
    ? Math.floor((status.uptimeSeconds % 3600) / 60)
    : null

  const activeChannelsValue = status && Number.isFinite(status.activeChannels)
    ? status.activeChannels
    : 'N/A'
  const activeTunersValue = status && Number.isFinite(status.activeTuners)
    ? status.activeTuners
    : 'N/A'
  const cpuValue = status && Number.isFinite(status.cpuPercent)
    ? `${status.cpuPercent.toFixed(1)}%`
    : 'N/A'
  const heapValue = status && Number.isFinite(status.heapUsedMb) && Number.isFinite(status.heapTotalMb)
    ? `${status.heapUsedMb} / ${status.heapTotalMb} MB`
    : 'N/A'
  const threadCountValue = status && Number.isFinite(status.threadCount)
    ? status.threadCount
    : 'N/A'
  const uptimeValue = uptimeHours != null && uptimeMins != null
    ? `${uptimeHours}h ${uptimeMins}m`
    : 'N/A'

  return (
    <div className="space-y-6">
      <h1 className="text-xl font-bold text-white">Dashboard</h1>

      {status && (
        <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-4">
          <StatCard label="Active Channels" value={activeChannelsValue} />
          <StatCard label="Active Tuners" value={activeTunersValue} />
          <StatCard label="CPU" value={cpuValue} />
          <StatCard label="Heap" value={heapValue} />
          <StatCard label="Threads" value={threadCountValue} />
          <StatCard label="Uptime" value={uptimeValue} />
        </div>
      )}

      {isInfoLoading && <p className="text-gray-400 text-sm">Loading info…</p>}
      {info && (
        <div className="bg-gray-900 rounded-lg p-4 border border-gray-800 text-sm text-gray-400 space-y-1">
          <div><span className="text-gray-300 font-medium">Version:</span> {info.version ?? 'N/A'}</div>
          <div><span className="text-gray-300 font-medium">JVM:</span> {info.jvm ?? 'N/A'} ({info.jvmVendor ?? 'N/A'})</div>
          <div><span className="text-gray-300 font-medium">OS:</span> {info.os ?? 'N/A'}</div>
        </div>
      )}
    </div>
  )
}

function StatCard({ label, value }: { label: string; value: string | number }) {
  return (
    <div className="bg-gray-900 rounded-lg p-4 border border-gray-800">
      <div className="text-xs text-gray-500 uppercase tracking-wide mb-1">{label}</div>
      <div className="text-2xl font-bold text-white">{value}</div>
    </div>
  )
}
