import { startTransition, useDeferredValue, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { channelsApi } from '../api/client'
import type { CallDTO, ChannelStateDTO, DecodeEventDTO } from '../api/client'
import { CaptureViewButton } from '../components/common/CaptureViewButton'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { stampEvents, type StableEvent } from '../utils/stableEvents'

const MAX_CALLS = 80
const MAX_EVENTS = 200

function callKey(call: CallDTO) {
  return `${call.channelUuid}|${call.channelName}|${call.event}|${call.eventType}|${call.protocol}|${call.from}|${call.to}|${call.details}|${call.frequencyHz}|${call.timeStart}|${call.timeslot}`
}

function formatTime(ms: number) {
  const d = new Date(ms)
  return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

function formatEventType(type: string | null) {
  if (!type) return '—'
  return type.replaceAll('_', ' ')
}

function matchesFilter(filter: string, values: Array<string | number | null | undefined>) {
  if (!filter) return true
  return values.some(value => String(value ?? '').toLowerCase().includes(filter))
}

function eventBucket(eventType: string | null): 'calls' | 'data' | 'other' {
  if (!eventType) return 'other'
  if (eventType.startsWith('CALL')) return 'calls'
  if (eventType.startsWith('DATA') || eventType.includes('GPS') || eventType.includes('PACKET')) return 'data'
  return 'other'
}

export function NowPlaying() {
  const navigate = useNavigate()
  const captureRef = useRef<HTMLDivElement>(null)
  const hasSeededRef = useRef(false)
  const missingUuidWarningKeysRef = useRef(new Set<string>())
  const { data: activeSeed = [] } = useQuery({
    queryKey: ['channels', 'active'],
    queryFn: channelsApi.getActive,
  })

  const [calls, setCalls] = useState<CallDTO[]>([])
  const [events, setEvents] = useState<StableEvent[]>([])
  const [activeChannels, setActiveChannels] = useState<Map<string, ChannelStateDTO>>(new Map())
  const [filterText, setFilterText] = useState('')
  const [scope, setScope] = useState<'all' | 'calls' | 'data' | 'other'>('calls')
  const deferredFilter = useDeferredValue(filterText.trim().toLowerCase())

  useEffect(() => {
    if (hasSeededRef.current || activeSeed.length === 0) {
      return
    }

    const seeded = new Map<string, ChannelStateDTO>()
    for (const channel of activeSeed) {
      const key = channel.uuid ?? String(channel.id)
      seeded.set(key, {
        uuid: key,
        name: channel.name,
        processing: channel.processing,
        event: 'SNAPSHOT',
      })
    }
    hasSeededRef.current = true
    setActiveChannels((current) => current.size > 0 ? current : seeded)
  }, [activeSeed])

  useStompSubscription('/topic/calls', msg => {
    let call: CallDTO
    try {
      call = JSON.parse(msg.body)
    } catch {
      console.warn('NowPlaying: malformed STOMP message on /topic/calls:', msg.body)
      return
    }

    startTransition(() => {
      setCalls(prev => {
        const nextLength = Math.min(MAX_CALLS, prev.length + 1)
        const next = new Array<CallDTO>(nextLength)
        next[0] = call

        for (let i = 1; i < nextLength; i += 1) {
          next[i] = prev[i - 1]
        }

        return next
      })
    })
  })

  useStompSubscription('/topic/events', msg => {
    let batch: DecodeEventDTO[]
    try {
      batch = JSON.parse(msg.body)
    } catch {
      console.warn('NowPlaying: malformed STOMP message on /topic/events:', msg.body)
      return
    }

    startTransition(() => {
      setEvents(prev => {
        const stamped = stampEvents(batch)
        const next = [...stamped, ...prev]
        return next.length > MAX_EVENTS ? next.slice(0, MAX_EVENTS) : next
      })
    })
  })

  useStompSubscription('/topic/channels/state', msg => {
    let state: ChannelStateDTO
    try {
      state = JSON.parse(msg.body)
    } catch {
      console.warn('NowPlaying: malformed STOMP message on /topic/channels/state:', msg.body)
      return
    }

    if (!state.uuid) {
      console.warn('NowPlaying: channel state missing uuid on /topic/channels/state:', state)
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

  const activeList = Array.from(activeChannels.values())

  useEffect(() => {
    for (const channel of activeList) {
      if (channel.uuid) {
        continue
      }

      const warningKey = channel.name
      if (!missingUuidWarningKeysRef.current.has(warningKey)) {
        missingUuidWarningKeysRef.current.add(warningKey)
        console.warn('NowPlaying: active channel missing uuid', { name: channel.name })
      }
    }
  }, [activeList])
  const filteredCalls = useMemo(() =>
    calls.filter(call =>
      matchesFilter(deferredFilter, [
        call.channelName,
        call.eventType,
        call.from,
        call.to,
        call.details,
        call.protocol,
        call.frequencyHz,
      ]),
    ),
    [calls, deferredFilter, matchesFilter],
  )

  const filteredEvents = useMemo(() =>
    events.filter(event => {
      const bucket = eventBucket(event.eventType)
      const matchesScope = scope === 'all' || bucket === scope
      return matchesScope && matchesFilter(deferredFilter, [
        event.channelName,
        event.eventType,
        event.from,
        event.to,
        event.details,
        event.protocol,
        event.frequencyHz,
      ])
    }),
    [events, deferredFilter, scope, matchesFilter, eventBucket],
  )

  const keyedCalls = useMemo(() => {
    const seen = new Map<string, number>()

    return filteredCalls.map(call => {
      const baseKey = callKey(call)
      const occurrence = (seen.get(baseKey) ?? 0) + 1
      seen.set(baseKey, occurrence)

      return {
        call,
        stableKey: occurrence === 1 ? baseKey : `${baseKey}|${occurrence}`,
      }
    })
  }, [filteredCalls])

  return (
    <div ref={captureRef} className="space-y-6">
      <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Monitoring</h1>
          <p className="text-sm text-gray-500">
            Live call deck with direct handoff into channel detail and recent decode activity.
          </p>
        </div>

        <div className="flex flex-col gap-3 sm:items-end">
          <CaptureViewButton targetRef={captureRef} fileName="monitoring" className="justify-end" />
          <div className="grid gap-3 sm:grid-cols-2">
          <label className="block">
            <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Filter</span>
            <input
              value={filterText}
              onChange={e => setFilterText(e.target.value)}
              placeholder="Channel, talkgroup, radio ID, details…"
              className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white placeholder:text-gray-600"
            />
          </label>
          <label className="block">
            <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Event Rail</span>
            <select
              value={scope}
              onChange={e => setScope(e.target.value as 'all' | 'calls' | 'data' | 'other')}
              className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white"
            >
              <option value="calls">Calls</option>
              <option value="all">All events</option>
              <option value="data">Data / GPS</option>
              <option value="other">Other control</option>
            </select>
          </label>
        </div>
        </div>
      </div>

      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-[0.2em] text-gray-500">Active Channels</h2>
          <span className="text-xs text-gray-500">{activeList.length} active</span>
        </div>

        {activeList.length === 0 ? (
          <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-6 text-sm text-gray-500">
            Waiting for active channels. Start a channel to populate the monitoring deck.
          </div>
        ) : (
          <div className="flex flex-wrap gap-2">
            {activeList.map((channel) => {
              return (
              <button
                key={channel.uuid ?? channel.name}
                onClick={() => channel.uuid && navigate(`/channels/${channel.uuid}`)}
                className="inline-flex items-center gap-2 rounded-full border border-emerald-800 bg-emerald-950/60 px-3 py-1.5 text-xs font-medium text-emerald-300 transition hover:border-emerald-700 hover:bg-emerald-950"
              >
                <span className="h-2 w-2 rounded-full bg-emerald-400" />
                {channel.name}
              </button>
              )
            })}
          </div>
        )}
      </section>

      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-[0.2em] text-gray-500">Call Deck</h2>
          <span className="text-xs text-gray-500">{filteredCalls.length} visible / {calls.length} retained</span>
        </div>

        {filteredCalls.length === 0 ? (
          <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-6 text-sm text-gray-500">
            {calls.length === 0
              ? 'Waiting for call activity.'
              : 'No calls match the current filter.'}
          </div>
        ) : (
          <div className="grid gap-3 lg:grid-cols-2 2xl:grid-cols-3">
            {keyedCalls.map(({ call, stableKey }) => {
              const callEvent = typeof call.event === 'string' ? call.event : ''
              const ended = callEvent === 'call.ended'
              return (
                <button
                  key={stableKey}
                  onClick={() => {
                    if (call.channelUuid) {
                      void navigate(`/channels/${call.channelUuid}`, { state: { handoffCall: call } })
                    }
                  }}
                  disabled={!call.channelUuid}
                  className={`rounded-2xl border p-4 text-left transition ${
                    ended
                      ? 'border-gray-800 bg-gray-900/70 hover:border-gray-700'
                      : 'border-blue-800 bg-linear-to-br from-blue-950/60 to-gray-950 hover:border-blue-700'
                  } disabled:cursor-default`}
                >
                  <div className="mb-3 flex items-start justify-between gap-3">
                    <div>
                      <div className="text-sm font-semibold text-white">{call.channelName ?? 'Unknown channel'}</div>
                      <div className="text-xs text-gray-500">
                        {call.frequencyHz ? `${(call.frequencyHz / 1_000_000).toFixed(4)} MHz` : 'No frequency'}
                      </div>
                    </div>
                    <span
                      className={`rounded-full px-2 py-1 text-[10px] font-medium uppercase tracking-wide ${
                        ended ? 'bg-gray-800 text-gray-400' : 'bg-blue-900 text-blue-300'
                      }`}
                    >
                      {callEvent.replace('call.', '') || 'unknown'}
                    </span>
                  </div>

                  <div className="space-y-1 text-xs">
                    <div className="text-green-400">{formatEventType(call.eventType)}</div>
                    <div className="text-gray-300">
                      <span className="text-gray-500">From:</span> <span className="font-mono">{call.from ?? '—'}</span>
                    </div>
                    <div className="text-gray-300">
                      <span className="text-gray-500">To:</span> <span className="font-mono">{call.to ?? '—'}</span>
                    </div>
                    <div className="text-gray-500">{call.details ?? 'No additional details'}</div>
                  </div>

                  <div className="mt-3 flex items-center justify-between text-[11px] text-gray-500">
                    <span>{call.timeStart ? formatTime(call.timeStart) : '—'}</span>
                    <span>{call.channelUuid ? 'Open channel detail' : 'Channel unavailable'}</span>
                  </div>
                </button>
              )
            })}
          </div>
        )}
      </section>

      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-[0.2em] text-gray-500">Live Event Rail</h2>
          <span className="text-xs text-gray-500">{filteredEvents.length} visible / {events.length} retained</span>
        </div>

        {filteredEvents.length === 0 ? (
          <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-6 text-sm text-gray-500">
            {events.length === 0
              ? 'Waiting for decode events.'
              : 'No events match the current filter.'}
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
                {filteredEvents.map(event => (
                  <tr key={event._stableId} className="bg-gray-950 hover:bg-gray-900/80">
                    <td className="whitespace-nowrap px-3 py-2 text-xs tabular-nums text-gray-500">
                      {event.timeStart ? formatTime(event.timeStart) : '—'}
                    </td>
                    <td className="px-3 py-2 text-xs text-blue-300">{event.channelName ?? '—'}</td>
                    <td className="px-3 py-2 text-xs font-medium text-green-400">{formatEventType(event.eventType)}</td>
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
    </div>
  )
}
