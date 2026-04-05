import { startTransition, useEffect, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { channelsApi, systemApi } from '../api/client'
import type { ChannelStateDTO, DecodeEventDTO, SystemStatusDTO } from '../api/client'
import { CaptureViewButton } from '../components/common/CaptureViewButton'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { useStompStore } from '../store/stompStore'
import { stampEvents, type StableEvent } from '../utils/stableEvents'

const MAX_RECENT_EVENTS = 12

function getOptionalChannelId(channel: ChannelStateDTO): string | number | null {
  const maybeId = (channel as unknown as { id?: unknown }).id
  if (typeof maybeId === 'string' || typeof maybeId === 'number') {
    return maybeId
  }

  return null
}

function formatPercent(value: number | null | undefined) {
  return Number.isFinite(value) ? `${(value as number).toFixed(1)}%` : 'N/A'
}

export function Dashboard() {
  const connected = useStompStore(s => s.connected)
  const captureRef = useRef<HTMLDivElement>(null)

  const { data: statusSeed, isLoading, error } = useQuery({
    queryKey: ['system', 'status'],
    queryFn: systemApi.getStatus,
  })

  const { data: activeSeed = [] } = useQuery({
    queryKey: ['channels', 'active'],
    queryFn: channelsApi.getActive,
  })

  const { data: info, isLoading: isInfoLoading } = useQuery({
    queryKey: ['system', 'info'],
    queryFn: systemApi.getInfo,
    staleTime: Infinity,
  })

  const [liveStatus, setLiveStatus] = useState<SystemStatusDTO | null>(null)
  const [recentEvents, setRecentEvents] = useState<StableEvent[]>([])
  const [activeChannels, setActiveChannels] = useState<Map<string, ChannelStateDTO>>(new Map())

  useEffect(() => {
    if (!statusSeed || connected) {
      return
    }

    setLiveStatus(statusSeed)
  }, [connected, statusSeed])

  useEffect(() => {
    if (connected) {
      return
    }

    const seeded = new Map<string, ChannelStateDTO>()
    activeSeed.forEach((channel, index) => {
      const key = channel.uuid
        ?? (channel.id != null ? String(channel.id) : `missing-${index}`)
      seeded.set(key, {
        uuid: key,
        name: channel.name,
        processing: channel.processing,
        event: 'SNAPSHOT',
      })
    })
    setActiveChannels(seeded)
  }, [activeSeed, connected])

  useStompSubscription('/topic/system/status', msg => {
    try {
      startTransition(() => {
        setLiveStatus(JSON.parse(msg.body) as SystemStatusDTO)
      })
    } catch {
      console.warn('Dashboard: malformed STOMP message on /topic/system/status:', msg.body)
    }
  })

  useStompSubscription('/topic/events', msg => {
    let batch: DecodeEventDTO[]
    try {
      batch = JSON.parse(msg.body)
    } catch {
      console.warn('Dashboard: malformed STOMP message on /topic/events:', msg.body)
      return
    }

    startTransition(() => {
      setRecentEvents(prev => {
        const stamped = stampEvents(batch)
        const next = [...stamped, ...prev]
        return next.length > MAX_RECENT_EVENTS ? next.slice(0, MAX_RECENT_EVENTS) : next
      })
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

    if (!state.uuid) {
      console.warn('Dashboard: received channel state without uuid; ignoring payload', state)
      return
    }
    const channelUuid = state.uuid

    startTransition(() => {
      setActiveChannels(prev => {
        const next = new Map(prev)
        if (state.processing) {
          next.set(channelUuid, state)
        } else {
          next.delete(channelUuid)
        }
        return next
      })
    })
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load system status</p>

  const status = liveStatus ?? statusSeed
  const activeEntries = Array.from(activeChannels.entries())
  const activeList = activeEntries.map(([, channel]) => channel)
  const uptimeHours = status && Number.isFinite(status.uptimeSeconds)
    ? Math.floor(status.uptimeSeconds / 3600)
    : null
  const uptimeMins = status && Number.isFinite(status.uptimeSeconds)
    ? Math.floor((status.uptimeSeconds % 3600) / 60)
    : null

  const uptimeValue = uptimeHours != null && uptimeMins != null
    ? `${uptimeHours}h ${uptimeMins}m`
    : 'N/A'

  return (
    <div ref={captureRef} className="space-y-6">
      <div className="flex flex-col gap-3 md:flex-row md:items-end md:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Dashboard</h1>
          <p className="text-sm text-gray-500">Live system health, active channels, and decode activity.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <CaptureViewButton targetRef={captureRef} fileName="dashboard" />
          <span
            className={`inline-flex items-center gap-2 rounded-full px-3 py-1 text-xs font-medium ${
              connected
                ? 'border border-emerald-800 bg-emerald-950/60 text-emerald-300'
                : 'border border-amber-800 bg-amber-950/60 text-amber-300'
            }`}
          >
            <span className={`h-2 w-2 rounded-full ${connected ? 'bg-emerald-400' : 'bg-amber-400'}`} />
            {connected ? 'Live updates connected' : 'Live updates reconnecting'}
          </span>
        </div>
      </div>

      {status && (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          <StatCard label="Active Channels" value={connected ? activeList.length : status.activeChannels} />
          <StatCard label="Active Tuners" value={status.activeTuners} />
          <StatCard label="CPU" value={formatPercent(status.cpuPercent)} />
          <StatCard label="Heap" value={`${status.heapUsedMb} / ${status.heapTotalMb} MB`} />
          <StatCard label="Threads" value={status.threadCount} />
          <StatCard label="Uptime" value={uptimeValue} />
        </div>
      )}

      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-[0.2em] text-gray-500">Active Now</h2>
          <Link to="/monitoring" className="text-xs text-blue-400 hover:text-blue-300">
            Open Monitoring
          </Link>
        </div>

        {activeList.length === 0 ? (
          <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-6 text-sm text-gray-500">
            No channels are actively processing right now.
          </div>
        ) : (
          <div className="grid gap-3 lg:grid-cols-2 xl:grid-cols-3">
            {activeEntries.map(([entryKey, channel]) => {
              const channelId = getOptionalChannelId(channel)
              const key = channel.uuid ?? (channelId != null ? `id:${channelId}` : entryKey)
              return (
              <Link
                key={key}
                to={channel.uuid ? `/channels/${channel.uuid}` : '/channels'}
                className="rounded-2xl border border-gray-800 bg-linear-to-br from-gray-900 to-gray-950 p-4 transition hover:border-blue-700 hover:bg-gray-900"
              >
                <div className="mb-2 flex items-center justify-between gap-3">
                  <span className="text-sm font-semibold text-white">{channel.name}</span>
                  <span className="inline-flex items-center gap-1 rounded-full bg-emerald-950 px-2 py-1 text-[10px] uppercase tracking-wide text-emerald-300">
                    <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
                    Active
                  </span>
                </div>
                <div className="text-xs text-gray-500">{(channel.event ?? '').replace(/^NOTIFICATION_/, '').replaceAll('_', ' ')}</div>
              </Link>
              )
            })}
          </div>
        )}
      </section>

      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-[0.2em] text-gray-500">Recent Events</h2>
          <Link to="/monitoring" className="text-xs text-blue-400 hover:text-blue-300">
            See all
          </Link>
        </div>

        {recentEvents.length === 0 ? (
          <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-6 text-sm text-gray-500">
            Waiting for decode activity. Start a channel to begin streaming live events into the dashboard.
          </div>
        ) : (
          <div className="overflow-hidden rounded-2xl border border-gray-800">
            <table className="w-full text-sm">
              <thead className="bg-gray-900 text-xs uppercase tracking-wide text-gray-500">
                <tr>
                  <th className="px-3 py-2 text-left font-medium">Time</th>
                  <th className="px-3 py-2 text-left font-medium">Channel</th>
                  <th className="px-3 py-2 text-left font-medium">Type</th>
                  <th className="px-3 py-2 text-left font-medium">From</th>
                  <th className="px-3 py-2 text-left font-medium">To</th>
                  <th className="hidden px-3 py-2 text-left font-medium xl:table-cell">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-800">
                {recentEvents.map(event => (
                  <tr key={event._stableId} className="bg-gray-950 hover:bg-gray-900/80">
                    <td className="whitespace-nowrap px-3 py-2 text-xs tabular-nums text-gray-500">
                      {event.timeStart
                        ? new Date(event.timeStart).toLocaleTimeString([], {
                          hour: '2-digit',
                          minute: '2-digit',
                          second: '2-digit',
                        })
                        : '—'}
                    </td>
                    <td className="px-3 py-2 text-xs text-blue-300">{event.channelName ?? '—'}</td>
                    <td className="px-3 py-2 text-xs font-medium text-green-400">
                      {event.eventType?.replaceAll('_', ' ') ?? '—'}
                    </td>
                    <td className="px-3 py-2 text-xs font-mono text-gray-300">{event.from ?? '—'}</td>
                    <td className="px-3 py-2 text-xs font-mono text-gray-400">{event.to ?? '—'}</td>
                    <td className="hidden max-w-md truncate px-3 py-2 text-xs text-gray-500 xl:table-cell">
                      {event.details ?? ''}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {isInfoLoading && <p className="text-sm text-gray-400">Loading system info…</p>}
      {info && (
        <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-4 text-sm text-gray-400">
          <div><span className="font-medium text-gray-300">Version:</span> {info.version ?? 'N/A'}</div>
          <div><span className="font-medium text-gray-300">JVM:</span> {info.jvm ?? 'N/A'} ({info.jvmVendor ?? 'N/A'})</div>
          <div><span className="font-medium text-gray-300">OS:</span> {info.os ?? 'N/A'}</div>
        </div>
      )}
    </div>
  )
}

function StatCard({ label, value }: { label: string; value: string | number }) {
  return (
    <div className="rounded-2xl border border-gray-800 bg-linear-to-br from-gray-900 to-gray-950 p-4">
      <div className="mb-2 text-[11px] uppercase tracking-[0.2em] text-gray-500">{label}</div>
      <div className="text-3xl font-semibold text-white">{value}</div>
    </div>
  )
}
