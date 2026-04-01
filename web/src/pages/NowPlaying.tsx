import { useState } from 'react'
import { useStompSubscription } from '../hooks/useStompSubscription'
import type { DecodeEventDTO, ChannelStateDTO } from '../api/client'

type StableEvent = DecodeEventDTO & { _stableId: string }

const MAX_EVENTS = 200

function formatTime(ms: number) {
  const d = new Date(ms)
  return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

function formatEventType(t: string | null) {
  if (!t) return '—'
  return t.replace(/_/g, ' ')
}

export function NowPlaying() {
  const [events, setEvents] = useState<StableEvent[]>([])
  const [activeChannels, setActiveChannels] = useState<Map<string, ChannelStateDTO>>(new Map())
  const [filter, setFilter] = useState<'all' | 'calls'>('all')

  useStompSubscription('/topic/events', msg => {
    let batch: DecodeEventDTO[]
    try {
      batch = JSON.parse(msg.body)
    } catch {
      console.warn('NowPlaying: malformed STOMP message on /topic/events:', msg.body)
      return
    }
    setEvents(prev => {
      const stamped = batch.map(e => ({ ...e, _stableId: `${Date.now()}-${Math.random()}` }))
      const next = [...stamped, ...prev]
      return next.length > MAX_EVENTS ? next.slice(0, MAX_EVENTS) : next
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
    setActiveChannels(prev => {
      const next = new Map(prev)
      if (state.uuid) {
        if (state.processing) {
          next.set(state.uuid, state)
        } else {
          next.delete(state.uuid)
        }
      }
      return next
    })
  })

  const displayed = filter === 'calls'
    ? events.filter(e => e.eventType?.startsWith('CALL'))
    : events

  const activeList = Array.from(activeChannels.values())

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Monitoring</h1>
        <div className="flex items-center gap-2">
          <span className="text-xs text-gray-500">{events.length} events (last {MAX_EVENTS})</span>
          <select
            value={filter}
            onChange={e => setFilter(e.target.value as 'all' | 'calls')}
            className="bg-gray-800 border border-gray-700 text-white text-xs rounded px-2 py-1"
          >
            <option value="all">All events</option>
            <option value="calls">Calls only</option>
          </select>
        </div>
      </div>

      {/* Active channels */}
      {activeList.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {activeList.map(ch => (
            <span
              key={ch.uuid ?? ch.name}
              className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-green-900/50 border border-green-700 text-green-300 text-xs"
            >
              <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
              {ch.name}
            </span>
          ))}
        </div>
      )}

      {/* Event table */}
      {displayed.length === 0 ? (
        <div className="rounded-lg border border-gray-800 bg-gray-900 p-8 text-center text-gray-500 text-sm">
          {events.length === 0
            ? 'Waiting for events — start a channel to begin monitoring.'
            : 'No call events yet.'}
        </div>
      ) : (
        <div className="rounded-lg border border-gray-800 overflow-hidden">
          <table className="w-full text-sm">
            <thead className="bg-gray-900">
              <tr className="text-left text-xs text-gray-500 uppercase">
                <th className="px-3 py-2 font-medium">Time</th>
                <th className="px-3 py-2 font-medium">Type</th>
                <th className="px-3 py-2 font-medium">Protocol</th>
                <th className="px-3 py-2 font-medium">From</th>
                <th className="px-3 py-2 font-medium">To</th>
                <th className="px-3 py-2 font-medium hidden lg:table-cell">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-800">
              {displayed.map((ev) => {
                const isCall = ev.eventType?.startsWith('CALL') ?? false
                return (
                  <tr
                    key={ev._stableId}
                    className={`${isCall ? 'bg-gray-950 hover:bg-gray-900' : 'bg-black/20 hover:bg-gray-900/50'} transition-colors`}
                  >
                    <td className="px-3 py-1.5 text-gray-500 tabular-nums whitespace-nowrap">
                      {ev.timeStart ? formatTime(ev.timeStart) : '—'}
                    </td>
                    <td className="px-3 py-1.5">
                      <span className={`text-xs font-medium ${isCall ? 'text-green-400' : 'text-gray-400'}`}>
                        {formatEventType(ev.eventType)}
                      </span>
                    </td>
                    <td className="px-3 py-1.5 text-gray-500 text-xs">{ev.protocol ?? '—'}</td>
                    <td className="px-3 py-1.5 text-blue-300 font-mono text-xs">{ev.from ?? '—'}</td>
                    <td className="px-3 py-1.5 text-gray-300 font-mono text-xs">{ev.to ?? '—'}</td>
                    <td className="px-3 py-1.5 text-gray-500 text-xs hidden lg:table-cell truncate max-w-xs">
                      {ev.details ?? ''}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
