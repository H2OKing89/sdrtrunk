import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { systemApi } from '../api/client'
import type { DecodeEventDTO, ChannelStateDTO } from '../api/client'

type StableEvent = DecodeEventDTO & { _stableId: string }
import { useStompSubscription } from '../hooks/useStompSubscription'
import { Link } from 'react-router-dom'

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

  const [recentEvents, setRecentEvents] = useState<StableEvent[]>([])
  const [activeChannels, setActiveChannels] = useState<Map<string, ChannelStateDTO>>(new Map())

  useStompSubscription('/topic/events', msg => {
    let batch: DecodeEventDTO[]
    try {
      batch = JSON.parse(msg.body)
    } catch {
      console.warn('Dashboard: malformed STOMP message on /topic/events:', msg.body)
      return
    }
    setRecentEvents(prev => {
      const stamped = batch.map(e => ({ ...e, _stableId: `${Date.now()}-${Math.random()}` }))
      const next = [...stamped, ...prev]
      return next.length > 10 ? next.slice(0, 10) : next
    })
  })

  useStompSubscription('/topic/channels/state', msg => {
    let state: ChannelStateDTO
    try {
      state = JSON.parse(msg.body)
    } catch {
      console.warn('Dashboard: malformed STOMP message on /topic/channels/state:', msg.body)
      return
    }
    if (!state.uuid) return
    setActiveChannels(prev => {
      const next = new Map(prev)
      if (state.processing) {
        next.set(state.uuid!, state)
      } else {
        next.delete(state.uuid!)
      }
      return next
    })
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

      {/* Live active channels from STOMP */}
      {activeChannels.size > 0 && (
        <div>
          <h2 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">Active Now</h2>
          <div className="flex flex-wrap gap-2">
            {Array.from(activeChannels.values()).map(ch => (
              <span
                key={ch.uuid ?? ch.name}
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-green-900/50 border border-green-700 text-green-300 text-xs"
              >
                <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
                {ch.name}
              </span>
            ))}
          </div>
        </div>
      )}

      {/* Recent events from STOMP */}
      {recentEvents.length > 0 && (
        <div>
          <div className="flex items-center justify-between mb-2">
            <h2 className="text-sm font-semibold text-gray-400 uppercase tracking-wide">Recent Events</h2>
            <Link to="/monitoring" className="text-xs text-blue-400 hover:text-blue-300">See all →</Link>
          </div>
          <div className="rounded-lg border border-gray-800 overflow-hidden">
            <table className="w-full text-xs">
              <tbody className="divide-y divide-gray-800">
                {recentEvents.map((ev) => (
                  <tr key={ev._stableId} className="bg-gray-950 hover:bg-gray-900 transition-colors">
                    <td className="px-3 py-1.5 text-gray-500 tabular-nums whitespace-nowrap w-24">
                      {ev.timeStart ? new Date(ev.timeStart).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' }) : '—'}
                    </td>
                    <td className="px-3 py-1.5 text-green-400 font-medium">
                      {ev.eventType?.replace(/_/g, ' ') ?? '—'}
                    </td>
                    <td className="px-3 py-1.5 text-blue-300 font-mono">{ev.from ?? '—'}</td>
                    <td className="px-3 py-1.5 text-gray-400 font-mono">{ev.to ?? '—'}</td>
                    <td className="px-3 py-1.5 text-gray-500 truncate max-w-xs hidden md:table-cell">{ev.details ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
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
