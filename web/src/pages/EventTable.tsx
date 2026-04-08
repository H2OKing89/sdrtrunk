import { useDeferredValue, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { eventsApi, type DecodeEventDTO } from '../api/client'
import { CaptureViewButton } from '../components/common/CaptureViewButton'
import { isDecodeEventDTO } from '../hooks/useLiveEvents'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { mergeDecodeEventBatch, matchesEventTextFilter, type EventScope } from '../utils/eventHistory'
import { stampEvents } from '../utils/stableEvents'

const RETAINED_EVENTS = 1_000

const SINCE_WINDOWS = [
  { value: 'all', label: 'All retained' },
  { value: '5m', label: 'Last 5 minutes' },
  { value: '15m', label: 'Last 15 minutes' },
  { value: '1h', label: 'Last hour' },
  { value: '24h', label: 'Last 24 hours' },
] as const

function formatTimestamp(ms: number) {
  return new Date(ms).toLocaleString([], {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  })
}

function formatFrequency(frequencyHz: number | null) {
  return frequencyHz ? `${(frequencyHz / 1_000_000).toFixed(4)} MHz` : '—'
}

function formatEventType(eventType: string | null) {
  return eventType ? eventType.replaceAll('_', ' ') : '—'
}

function resolveSinceMs(windowKey: (typeof SINCE_WINDOWS)[number]['value']): number | null {
  const now = Date.now()

  switch (windowKey) {
    case '5m':
      return now - 5 * 60_000
    case '15m':
      return now - 15 * 60_000
    case '1h':
      return now - 60 * 60_000
    case '24h':
      return now - 24 * 60 * 60_000
    default:
      return null
  }
}

export function EventTable() {
  const navigate = useNavigate()
  const captureRef = useRef<HTMLDivElement>(null)
  const queryClient = useQueryClient()
  const [filterText, setFilterText] = useState('')
  const [scope, setScope] = useState<EventScope>('all')
  const [protocol, setProtocol] = useState('all')
  const [eventType, setEventType] = useState('all')
  const [sinceWindow, setSinceWindow] = useState<(typeof SINCE_WINDOWS)[number]['value']>('15m')
  const [timeTick, setTimeTick] = useState(0)
  const deferredFilter = useDeferredValue(filterText.trim().toLowerCase())

  useEffect(() => {
    const intervalId = window.setInterval(() => {
      setTimeTick((current) => current + 1)
    }, 5_000)

    return () => {
      window.clearInterval(intervalId)
    }
  }, [])

  const { data: retainedEvents = [], isLoading, error, refetch, isFetching } = useQuery({
    queryKey: ['events', 'history'],
    queryFn: () => eventsApi.getAll(),
    staleTime: 30_000,
  })

  useStompSubscription('/topic/events', msg => {
    try {
      const parsed: unknown = JSON.parse(msg.body)
      const batch = Array.isArray(parsed)
        ? parsed.filter(isDecodeEventDTO)
        : isDecodeEventDTO(parsed)
          ? [parsed]
          : []

      if (batch.length === 0) {
        if (import.meta.env.DEV) {
          console.warn('EventTable: payload on /topic/events failed DTO validation', parsed)
        }
        return
      }

      queryClient.setQueryData<DecodeEventDTO[]>(['events', 'history'], existing =>
        mergeDecodeEventBatch(existing, batch, RETAINED_EVENTS),
      )
    } catch (subscriptionError) {
      console.warn('EventTable: malformed STOMP message on /topic/events:', msg.body, subscriptionError)
    }
  })

  const protocolOptions = useMemo(() =>
    Array.from(new Set(retainedEvents.map(event => event.protocol).filter((value): value is string => Boolean(value)))).sort(),
    [retainedEvents],
  )

  const eventTypeOptions = useMemo(() =>
    Array.from(new Set(retainedEvents.map(event => event.eventType).filter((value): value is string => Boolean(value)))).sort(),
    [retainedEvents],
  )

  const sinceMs = useMemo(() => resolveSinceMs(sinceWindow), [sinceWindow, timeTick])

  const filteredEvents = useMemo(() => {
    return retainedEvents.filter(event =>
      matchesEventTextFilter(event, deferredFilter, scope, protocol, eventType, sinceMs),
    )
  }, [deferredFilter, eventType, protocol, retainedEvents, scope, sinceMs])
  const stampedEvents = useMemo(() => stampEvents(filteredEvents), [filteredEvents])

  if (isLoading) {
    return <p className="text-gray-400">Loading retained event history…</p>
  }

  if (error) {
    return <p className="text-red-400">Failed to load retained event history.</p>
  }

  return (
    <div ref={captureRef} className="space-y-6">
      <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Event History</h1>
          <p className="text-sm text-gray-500">
            Retained decode events across all active channels with live STOMP updates layered on top.
          </p>
        </div>

        <div className="flex flex-col gap-3 sm:items-end">
          <div className="flex items-center gap-3">
            <CaptureViewButton targetRef={captureRef} fileName="event-history" className="justify-end" />
            <button
              onClick={() => void refetch()}
              disabled={isFetching}
              className="rounded-lg border border-gray-700 px-3 py-2 text-sm text-gray-200 transition hover:border-gray-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-50"
            >
              {isFetching ? 'Refreshing…' : 'Refresh'}
            </button>
          </div>

          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <label className="block">
              <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Filter</span>
              <input
                value={filterText}
                onChange={event => setFilterText(event.target.value)}
                placeholder="Channel, radio, talkgroup, details…"
                className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white placeholder:text-gray-600"
              />
            </label>
            <label className="block">
              <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Scope</span>
              <select
                value={scope}
                onChange={event => setScope(event.target.value as EventScope)}
                className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white"
              >
                <option value="all">All events</option>
                <option value="calls">Calls</option>
                <option value="data">Data / GPS</option>
                <option value="other">Other control</option>
              </select>
            </label>
            <label className="block">
              <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Protocol</span>
              <select
                value={protocol}
                onChange={event => setProtocol(event.target.value)}
                className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white"
              >
                <option value="all">All protocols</option>
                {protocolOptions.map(option => (
                  <option key={option} value={option}>{option}</option>
                ))}
              </select>
            </label>
            <label className="block">
              <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Window</span>
              <select
                value={sinceWindow}
                onChange={event => setSinceWindow(event.target.value as (typeof SINCE_WINDOWS)[number]['value'])}
                className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white"
              >
                {SINCE_WINDOWS.map(option => (
                  <option key={option.value} value={option.value}>{option.label}</option>
                ))}
              </select>
            </label>
          </div>

          <label className="block w-full xl:max-w-xs">
            <span className="mb-1 block text-xs uppercase tracking-wide text-gray-500">Event Type</span>
            <select
              value={eventType}
              onChange={event => setEventType(event.target.value)}
              className="w-full rounded-xl border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-white"
            >
              <option value="all">All types</option>
              {eventTypeOptions.map(option => (
                <option key={option} value={option}>{formatEventType(option)}</option>
              ))}
            </select>
          </label>
        </div>
      </div>

      <div className="flex items-center justify-between text-xs uppercase tracking-[0.2em] text-gray-500">
        <span>{filteredEvents.length} visible / {retainedEvents.length} retained</span>
        <span>Live topic: /topic/events</span>
      </div>

      {stampedEvents.length === 0 ? (
        <div className="rounded-2xl border border-gray-800 bg-gray-900/60 p-6 text-sm text-gray-500">
          {retainedEvents.length === 0
            ? 'No retained decode events are available yet. Start a channel and wait for activity.'
            : 'No retained decode events match the current filters.'}
        </div>
      ) : (
        <div className="overflow-hidden rounded-2xl border border-gray-800 bg-gray-900/60">
          <div className="max-h-[70vh] overflow-auto">
            <table className="w-full text-sm">
              <thead className="sticky top-0 bg-gray-950 text-xs uppercase tracking-wide text-gray-500">
                <tr>
                  <th className="px-3 py-2 text-left font-medium">Time</th>
                  <th className="px-3 py-2 text-left font-medium">Channel</th>
                  <th className="px-3 py-2 text-left font-medium">Type</th>
                  <th className="px-3 py-2 text-left font-medium">Protocol</th>
                  <th className="px-3 py-2 text-left font-medium">From</th>
                  <th className="px-3 py-2 text-left font-medium">To</th>
                  <th className="px-3 py-2 text-left font-medium">Frequency</th>
                  <th className="px-3 py-2 text-left font-medium">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-800">
                {stampedEvents.map(event => {
                  const clickable = Boolean(event.channelUuid)

                  return (
                    <tr
                      key={event._stableId}
                      role={clickable ? 'button' : undefined}
                      tabIndex={clickable ? 0 : undefined}
                      className={`bg-gray-950 text-gray-300 transition hover:bg-gray-900/80 ${clickable ? 'cursor-pointer' : ''}`}
                      onClick={() => {
                        if (event.channelUuid) {
                          void navigate(`/channels/${event.channelUuid}`)
                        }
                      }}
                      onKeyDown={(keyboardEvent) => {
                        if (!clickable || !event.channelUuid) {
                          return
                        }

                        if (keyboardEvent.key === 'Enter' || keyboardEvent.key === ' ') {
                          keyboardEvent.preventDefault()
                          void navigate(`/channels/${event.channelUuid}`)
                        }
                      }}
                    >
                      <td className="whitespace-nowrap px-3 py-2 text-xs tabular-nums text-gray-500">
                        {formatTimestamp(event.timeStart)}
                      </td>
                      <td className="px-3 py-2">
                        <div className="font-medium text-white">{event.channelName ?? 'Unknown channel'}</div>
                        <div className="font-mono text-[11px] text-gray-500">{event.channelUuid ?? 'No UUID'}</div>
                      </td>
                      <td className="px-3 py-2 text-xs font-medium text-blue-300">{formatEventType(event.eventType)}</td>
                      <td className="px-3 py-2 text-xs text-gray-400">{event.protocol ?? '—'}</td>
                      <td className="px-3 py-2 font-mono text-xs text-gray-300">{event.from ?? '—'}</td>
                      <td className="px-3 py-2 font-mono text-xs text-gray-400">{event.to ?? '—'}</td>
                      <td className="whitespace-nowrap px-3 py-2 text-xs text-gray-400">{formatFrequency(event.frequencyHz)}</td>
                      <td className="max-w-lg px-3 py-2 text-xs text-gray-500">{event.details ?? '—'}</td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  )
}