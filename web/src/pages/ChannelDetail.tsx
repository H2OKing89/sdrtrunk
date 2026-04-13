import React, { startTransition, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useBlocker, useLocation, useParams, useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { channelsApi, getApiErrorMessage, tunersApi, type CallDTO, type ChannelDTO, type ChannelRequest, type ChannelStateDTO, type DecodeEventDTO, type MessageHistoryDTO, type SignalQualityDTO } from '../api/client'
import { useChannelTypeOptions } from '../hooks/useChannelTypeOptions'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { deepEqual } from '../utils/deepEqual'
import { stampEvents, type StableEvent } from '../utils/stableEvents'
import { ConfirmationModal } from '../components/common/ConfirmationModal'

function formatHistoryTime(timestamp: number) {
  return new Date(timestamp).toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  })
}

export function eventKey(event: DecodeEventDTO) {
  return JSON.stringify({
    channelUuid: event.channelUuid ?? null,
    timeStart: event.timeStart ?? null,
    timeEnd: event.timeEnd ?? null,
    duration: event.duration ?? null,
    eventType: event.eventType ?? null,
    protocol: event.protocol ?? null,
    from: event.from ?? null,
    to: event.to ?? null,
    details: event.details ?? null,
    frequencyHz: event.frequencyHz ?? null,
    timeslot: event.timeslot ?? null,
  })
}

function messageHistoryKey(message: MessageHistoryDTO) {
  return JSON.stringify({
    timestamp: Number.isFinite(message.timestamp) ? message.timestamp : null,
    protocol: message.protocol ?? null,
    valid: message.valid,
    timeslot: message.timeslot,
    summary: message.summary,
    identifiers: message.identifiers,
  })
}

// Matches RFC 9562 UUID versions 1–8.
function isUuid(value: string) {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value)
}

function arraysEqual(a: string[] | undefined, b: string[] | undefined): boolean {
  const aa = a ?? []
  const bb = b ?? []
  if (aa.length !== bb.length) return false
  const sortedA = [...aa].sort()
  const sortedB = [...bb].sort()
  for (let i = 0; i < sortedA.length; i++) {
    if (sortedA[i] !== sortedB[i]) return false
  }
  return true
}

/** Stable deep-equality for Record<string, unknown> that is field-order-insensitive. */
function configsEqual(a: Record<string, unknown> | undefined, b: Record<string, unknown> | undefined): boolean {
  return deepEqual(a, b)
}

interface ChannelEditorDraft {
  name: string
  system: string
  site: string
  aliasListName: string
  frequencyListText: string
  decoderType: string
  decoderConfig: Record<string, unknown>
  auxiliaryDecoders: string[]
  recordingTypes: string[]
  eventLogTypes: string[]
  autoStart: boolean
  preferredTuner: string
  preferredFrequencyHz: string
  frequencyRotationDelayMs: string
  autoStartOrder: string
}

function formatFrequencyListInput(frequencies: number[] | undefined): string {
  return (frequencies ?? []).join('\n')
}

function normalizeFrequencyListDraftText(value: string): string {
  return value
    .split(/[\s,]+/)
    .map(token => token.trim())
    .filter(Boolean)
    .join(',')
}

function formatOptionalNumberInput(value: number | null | undefined): string {
  return value == null ? '' : String(value)
}

function createChannelEditorDraft(channel: ChannelDTO): ChannelEditorDraft {
  return {
    name: channel.name ?? '',
    system: channel.system ?? '',
    site: channel.site ?? '',
    aliasListName: channel.aliasListName ?? '',
    frequencyListText: formatFrequencyListInput(channel.frequencyList),
    decoderType: channel.decoderType ?? '',
    decoderConfig: { ...(channel.decoderConfig ?? {}) },
    auxiliaryDecoders: [...(channel.auxiliaryDecoders ?? [])],
    recordingTypes: [...(channel.recordingTypes ?? [])],
    eventLogTypes: [...(channel.eventLogTypes ?? [])],
    autoStart: channel.autoStart ?? false,
    preferredTuner: channel.preferredTuner ?? '',
    preferredFrequencyHz: formatOptionalNumberInput(channel.preferredFrequencyHz),
    frequencyRotationDelayMs: formatOptionalNumberInput(channel.frequencyRotationDelayMs),
    autoStartOrder: formatOptionalNumberInput(channel.autoStartOrder),
  }
}

function parseFrequencyListInput(value: string): { values?: number[]; error?: string } {
  const tokens = value
    .split(/[\s,]+/)
    .map(token => token.trim())
    .filter(Boolean)

  if (tokens.length === 0) {
    return { error: 'At least one frequency is required.' }
  }

  const values: number[] = []

  for (const token of tokens) {
    if (!/^\d+$/.test(token)) {
      return { error: `Frequency "${token}" must be a positive integer in Hz.` }
    }

    const parsed = Number.parseInt(token, 10)
    if (!Number.isFinite(parsed) || parsed <= 0) {
      return { error: `Frequency "${token}" must be a positive integer in Hz.` }
    }

    values.push(parsed)
  }

  return { values }
}

function parseOptionalPositiveInteger(value: string, label: string): { value?: number; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return {}
  }

  if (!/^\d+$/.test(trimmed)) {
    return { error: `${label} must be a positive integer.` }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return { error: `${label} must be a positive integer.` }
  }

  return { value: parsed }
}

function parseAutoStartOrderInput(value: string): { value?: number; clear: boolean; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return { clear: true }
  }

  if (!/^\d+$/.test(trimmed)) {
    return { clear: false, error: 'Auto-start order must be a positive integer.' }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return { clear: false, error: 'Auto-start order must be a positive integer.' }
  }

  return { value: parsed, clear: false }
}

function buildChannelRequestFromDraft(draft: ChannelEditorDraft): { request?: ChannelRequest; error?: string } {
  const name = draft.name.trim()
  if (!name) {
    return { error: 'Channel name is required.' }
  }

  const decoderType = draft.decoderType.trim()
  if (!decoderType) {
    return { error: 'Decoder type is required.' }
  }

  const frequencyList = parseFrequencyListInput(draft.frequencyListText)
  if (frequencyList.error || !frequencyList.values || frequencyList.values.length === 0) {
    return { error: frequencyList.error ?? 'At least one frequency is required.' }
  }

  const preferredFrequencyHz = parseOptionalPositiveInteger(draft.preferredFrequencyHz, 'Preferred frequency')
  if (preferredFrequencyHz.error) {
    return { error: preferredFrequencyHz.error }
  }

  const frequencyRotationDelayMs = parseOptionalPositiveInteger(draft.frequencyRotationDelayMs, 'Frequency rotation delay')
  if (frequencyRotationDelayMs.error) {
    return { error: frequencyRotationDelayMs.error }
  }

  const autoStartOrder = parseAutoStartOrderInput(draft.autoStartOrder)
  if (autoStartOrder.error) {
    return { error: autoStartOrder.error }
  }

  return {
    request: {
      name,
      system: draft.system.trim(),
      site: draft.site.trim(),
      aliasListName: draft.aliasListName.trim(),
      frequencyHz: frequencyList.values[0],
      frequencyList: frequencyList.values,
      decoderType,
      decoderConfig: draft.decoderConfig,
      auxiliaryDecoders: draft.auxiliaryDecoders,
      recordingTypes: draft.recordingTypes,
      eventLogTypes: draft.eventLogTypes,
      autoStart: draft.autoStart,
      preferredTuner: draft.preferredTuner.trim(),
      preferredFrequencyHz: preferredFrequencyHz.value,
      frequencyRotationDelayMs: frequencyRotationDelayMs.value,
      autoStartOrder: autoStartOrder.clear ? 0 : autoStartOrder.value,
    },
  }
}

function compareDraftToChannel(draft: ChannelEditorDraft, channel: ChannelDTO): boolean {
  return (
    draft.name === (channel.name ?? '')
    && draft.system === (channel.system ?? '')
    && draft.site === (channel.site ?? '')
    && draft.aliasListName === (channel.aliasListName ?? '')
    && normalizeFrequencyListDraftText(draft.frequencyListText) === normalizeFrequencyListDraftText(formatFrequencyListInput(channel.frequencyList))
    && draft.decoderType === (channel.decoderType ?? '')
    && configsEqual(draft.decoderConfig, channel.decoderConfig ?? undefined)
    && arraysEqual(draft.auxiliaryDecoders, channel.auxiliaryDecoders)
    && arraysEqual(draft.recordingTypes, channel.recordingTypes)
    && arraysEqual(draft.eventLogTypes, channel.eventLogTypes)
    && draft.autoStart === (channel.autoStart ?? false)
    && draft.preferredTuner.trim() === (channel.preferredTuner ?? '')
    && draft.preferredFrequencyHz.trim() === formatOptionalNumberInput(channel.preferredFrequencyHz)
    && draft.frequencyRotationDelayMs.trim() === formatOptionalNumberInput(channel.frequencyRotationDelayMs)
    && draft.autoStartOrder.trim() === formatOptionalNumberInput(channel.autoStartOrder)
  )
}

interface ChannelDetailLocationState {
  handoffCall?: CallDTO
  openEditor?: boolean
}

export function ChannelDetail() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const [mutationError, setMutationError] = useState<string | null>(null)
  const [liveEvents, setLiveEvents] = useState<StableEvent[]>([])
  const [signal, setSignal] = useState<SignalQualityDTO | null>(null)
  const [processingOverride, setProcessingOverride] = useState<boolean | null>(null)
  const [historySeeded, setHistorySeeded] = useState(false)
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false)
  // Shared ref so ChannelEditor can advertise dirty state and the delete mutation
  // can clear it before programmatic navigation, preventing a spurious blocker dialog.
  const editorIsDirtyRef = useRef(false)
  const locationState = location.state as ChannelDetailLocationState | null
  const handoffCall = locationState?.handoffCall
  const shouldOpenEditor = locationState?.openEditor === true
  const channelIdentifier = id ?? null
  const routeUsesUuid = channelIdentifier !== null && isUuid(channelIdentifier)

  const { data: channel, isLoading, error } = useQuery({
    queryKey: ['channels', 'detail', channelIdentifier],
    queryFn: () => {
      if (!channelIdentifier) throw new Error('No id')
      if (routeUsesUuid) {
        return channelsApi.getByUuid(channelIdentifier)
      }

      const numericId = Number(channelIdentifier)
      if (!Number.isInteger(numericId)) {
        throw new Error(`Invalid channel id: ${channelIdentifier}`)
      }

      return channelsApi.getById(numericId)
    },
    enabled: !!channelIdentifier,
  })

  const channelUuid = channel?.uuid ?? (routeUsesUuid ? channelIdentifier : null)

  const { data: eventHistory = [] } = useQuery({
    queryKey: ['channels', channelUuid, 'events'],
    queryFn: () => {
      if (!channelUuid) throw new Error('No uuid')
      return channelsApi.getEventHistory(channelUuid)
    },
    enabled: !!channelUuid,
  })

  const { data: messageHistory = [] } = useQuery({
    queryKey: ['channels', channelUuid, 'messages'],
    queryFn: () => {
      if (!channelUuid) throw new Error('No uuid')
      return channelsApi.getMessageHistory(channelUuid)
    },
    enabled: !!channelUuid,
    refetchInterval: 5_000,
  })

  useEffect(() => {
    setLiveEvents([])
    setSignal(null)
    setProcessingOverride(null)
    setHistorySeeded(false)
  }, [channelIdentifier])

  useEffect(() => {
    if (eventHistory.length === 0 || historySeeded) {
      return
    }

    startTransition(() => {
      setLiveEvents(prev => {
        const existing = new Set(prev.map(eventKey))
        const seededHistory = stampEvents([...eventHistory].reverse())
          .filter(event => !existing.has(eventKey(event)))
        const merged = [...prev, ...seededHistory]
        return merged.length > 200 ? merged.slice(0, 200) : merged
      })

      setHistorySeeded(true)
    })
  }, [eventHistory, historySeeded])

  useStompSubscription(channelUuid ? `/topic/events/${channelUuid}` : '', msg => {
    let event: DecodeEventDTO
    try {
      event = JSON.parse(msg.body)
    } catch {
      console.warn(`ChannelDetail: malformed STOMP message on /topic/events/${channelUuid ?? 'unavailable'}:`, msg.body)
      return
    }

    startTransition(() => {
      setLiveEvents(prev => {
        const next = [...stampEvents([event]), ...prev]
        return next.length > 200 ? next.slice(0, 200) : next
      })
    })
  }, !!channelUuid)

  const onSignalMessage = useCallback((msg: { body: string }) => {
    try {
      const dto: SignalQualityDTO = JSON.parse(msg.body)
      if (dto.channelUuid === channelUuid) {
        setSignal(dto)
      }
    } catch (error) {
      console.warn('ChannelDetail: malformed SignalQualityDTO payload', error, msg.body)
    }
  }, [channelUuid])

  useStompSubscription('/topic/channels/state', (msg) => {
    let state: ChannelStateDTO
    try {
      state = JSON.parse(msg.body)
    } catch {
      console.warn('ChannelDetail: malformed ChannelStateDTO payload', msg.body)
      return
    }
    if (state.uuid === channelUuid) {
      setProcessingOverride(state.processing)
    }
  }, !!channelUuid)

  const isProcessing = processingOverride ?? channel?.processing ?? false

  useStompSubscription('/topic/channels/signal', onSignalMessage, !!channelUuid && isProcessing)

  const startMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.start(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['channels'] }) },
    onError: (e) => setMutationError(getApiErrorMessage(e, 'Start failed.')),
  })

  const stopMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.stop(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['channels'] }) },
    onError: (e) => setMutationError(getApiErrorMessage(e, 'Stop failed.')),
  })

  const cloneMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.clone(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: (clonedChannel) => {
      setMutationError(null)
      void queryClient.invalidateQueries({ queryKey: ['channels'] })

      const clonedRouteId = clonedChannel.uuid ?? (clonedChannel.id != null ? String(clonedChannel.id) : null)
      if (!clonedRouteId) {
        setMutationError('Channel cloned, but the copy returned no identifier. Refresh and open it from the list.')
        return
      }

      editorIsDirtyRef.current = false
      void navigate(`/channels/${clonedRouteId}`, { state: { openEditor: true } })
    },
    onError: (e) => setMutationError(getApiErrorMessage(e, 'Clone failed.')),
  })

  const deleteMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.delete(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => {
      setMutationError(null)
      queryClient.invalidateQueries({ queryKey: ['channels'] })
      // Clear the editor dirty flag so the blocker doesn't intercept the programmatic navigation.
      editorIsDirtyRef.current = false
      navigate('/channels')
    },
    onError: (e) => setMutationError(getApiErrorMessage(e, 'Delete failed.')),
  })

  const keyedMessages = useMemo(() => {
    const seen = new Map<string, number>()
    return [...messageHistory].reverse().map(message => {
      const baseKey = messageHistoryKey(message)
      const occurrence = (seen.get(baseKey) ?? 0) + 1
      seen.set(baseKey, occurrence)
      return {
        message,
        stableKey: occurrence === 1 ? baseKey : `${baseKey}|${occurrence}`,
      }
    })
  }, [messageHistory])

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error || !channel) return <p className="text-red-400">Channel not found</p>

  const freqMhz = channel.frequencyList.length > 0
    ? `${(channel.frequencyList[0] / 1_000_000).toFixed(4)} MHz${channel.frequencyList.length > 1 ? ` (+${channel.frequencyList.length - 1})` : ''}`
    : '—'
  const frequencyListSummary = channel.frequencyList
    .map(frequency => `${(frequency / 1_000_000).toFixed(4)} MHz`)
    .join(', ')
  const uuid = channel.uuid ?? ''
  const supportsUuidActions = uuid.length > 0
  const auxiliaryDecoders = channel.auxiliaryDecoders ?? []
  const recordingTypes = channel.recordingTypes ?? []
  const eventLogTypes = channel.eventLogTypes ?? []

  return (
    <div className="max-w-6xl space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <button
            onClick={() => navigate('/channels')}
            className="text-sm text-gray-400 hover:text-white mb-1 block"
          >
            ← All Channels
          </button>
          <h1 className="text-xl font-bold text-white">{channel.name}</h1>
        </div>
        <div className="flex gap-2">
          {isProcessing ? (
            <button
              onClick={() => {
                if (supportsUuidActions) {
                  stopMutation.mutate(uuid)
                }
              }}
              disabled={!supportsUuidActions || stopMutation.isPending}
              className="px-3 py-1.5 bg-yellow-700 hover:bg-yellow-600 text-white text-sm rounded disabled:opacity-50"
            >
              Stop
            </button>
          ) : (
            <button
              onClick={() => {
                if (supportsUuidActions) {
                  startMutation.mutate(uuid)
                }
              }}
              disabled={!supportsUuidActions || startMutation.isPending}
              className="px-3 py-1.5 bg-green-700 hover:bg-green-600 text-white text-sm rounded disabled:opacity-50"
            >
              Start
            </button>
          )}
          <button
            onClick={() => {
              if (supportsUuidActions) {
                cloneMutation.mutate(uuid)
              }
            }}
            disabled={!supportsUuidActions || cloneMutation.isPending}
            className="px-3 py-1.5 bg-slate-700 hover:bg-slate-600 text-white text-sm rounded disabled:opacity-50"
          >
            {cloneMutation.isPending ? 'Cloning…' : 'Clone'}
          </button>
          <button
            onClick={() => {
              if (supportsUuidActions) {
                setDeleteConfirmOpen(true)
              }
            }}
            disabled={!supportsUuidActions || deleteMutation.isPending}
            className="px-3 py-1.5 bg-red-900 hover:bg-red-800 text-white text-sm rounded disabled:opacity-50"
          >
            Delete
          </button>
        </div>
      </div>

      {mutationError && (
        <p className="text-red-400 text-sm">{mutationError}</p>
      )}

      {deleteConfirmOpen && (
        <ConfirmationModal
          title="Delete Channel"
          description={`Delete channel "${channel.name}"? This action cannot be undone.`}
          confirmLabel="Delete"
          confirmBusy={deleteMutation.isPending}
          onConfirm={() => {
            setDeleteConfirmOpen(false)
            deleteMutation.mutate(uuid)
          }}
          onCancel={() => setDeleteConfirmOpen(false)}
        />
      )}

      {!supportsUuidActions && (
        <p className="text-amber-300 text-sm">This channel is missing a UUID, so live history and control actions are unavailable.</p>
      )}

      {handoffCall && handoffCall.channelUuid === channelUuid && (
        <div className="rounded-2xl border border-blue-800 bg-blue-950/40 p-4 text-sm">
          <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
            <div>
              <div className="font-semibold text-blue-200">Monitoring handoff active</div>
              <div className="text-blue-100/80">
                {handoffCall.eventType?.replaceAll('_', ' ') ?? 'Live call'} from{' '}
                <span className="font-mono">{handoffCall.from ?? '—'}</span> to{' '}
                <span className="font-mono">{handoffCall.to ?? '—'}</span> at{' '}
                {handoffCall.timeStart ? formatHistoryTime(handoffCall.timeStart) : '—'}.
              </div>
            </div>
            <button
              onClick={() => navigate('/monitoring')}
              className="rounded-lg border border-blue-700 px-3 py-1.5 text-xs font-medium text-blue-200 transition hover:bg-blue-900/40"
            >
              Return to Monitoring
            </button>
          </div>
        </div>
      )}

      <div className="rounded-lg border border-gray-800 bg-gray-900 divide-y divide-gray-800">
        <Row label="Status">
          {isProcessing ? (
            <span className="inline-flex items-center gap-1.5 text-green-400">
              <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
              Active
            </span>
          ) : (
            <span className="text-gray-500">Idle</span>
          )}
        </Row>
        <Row label="System / Site">
          {[channel.system, channel.site].filter(Boolean).join(' / ') || '—'}
        </Row>
        <Row label="Decoder">{channel.decoderType ?? '—'}</Row>
        <Row label="Frequency">{freqMhz}</Row>
        {channel.frequencyList.length > 1 && (
          <Row label="Frequencies">{frequencyListSummary}</Row>
        )}
        <Row label="Alias List">{channel.aliasListName ?? '—'}</Row>
        <Row label="Auto Start">{channel.autoStart ? 'Yes' : 'No'}</Row>
        <Row label="Auto Start Order">{channel.autoStartOrder ?? '—'}</Row>
        <Row label="Preferred Tuner">{channel.preferredTuner ?? '—'}</Row>
        <Row label="Preferred Frequency">
          {channel.preferredFrequencyHz != null ? `${(channel.preferredFrequencyHz / 1_000_000).toFixed(4)} MHz` : '—'}
        </Row>
        <Row label="Rotation Delay">
          {channel.frequencyRotationDelayMs != null ? `${channel.frequencyRotationDelayMs} ms` : '—'}
        </Row>
        {auxiliaryDecoders.length > 0 && (
          <Row label="Aux Decoders">{auxiliaryDecoders.join(', ')}</Row>
        )}
        {recordingTypes.length > 0 && (
          <Row label="Recording">{recordingTypes.join(', ')}</Row>
        )}
        {eventLogTypes.length > 0 && (
          <Row label="Event Logs">{eventLogTypes.join(', ')}</Row>
        )}
        {channel.decoderConfig && Object.keys(channel.decoderConfig).length > 0 && (
          <Row label="Decoder Config">
            <span className="font-mono text-xs text-gray-300 break-all">
              {Object.entries(channel.decoderConfig)
                .map(([k, v]) => `${k}: ${String(v)}`)
                .join(' · ')}
            </span>
          </Row>
        )}
        <Row label="UUID">{uuid || '—'}</Row>
      </div>

      {isProcessing && signal && (
        <SignalQualityPanel signal={signal} />
      )}

      <div className="grid gap-6 xl:grid-cols-2">
        <section className="rounded-2xl border border-gray-800 bg-gray-900/60">
          <div className="border-b border-gray-800 px-4 py-3">
            <div className="text-sm font-semibold text-white">Event History</div>
            <div className="text-xs text-gray-500">Retained channel activity plus live per-channel updates.</div>
          </div>
          {liveEvents.length === 0 ? (
            <EmptyHistory message="No retained decode events for this channel yet." />
          ) : (
            <div className="max-h-112 overflow-auto">
              <table className="w-full text-sm">
                <thead className="bg-gray-900 text-xs uppercase tracking-wide text-gray-500">
                  <tr>
                    <th className="px-3 py-2 text-left font-medium">Time</th>
                    <th className="px-3 py-2 text-left font-medium">Type</th>
                    <th className="px-3 py-2 text-left font-medium">From</th>
                    <th className="px-3 py-2 text-left font-medium">To</th>
                    <th className="px-3 py-2 text-left font-medium">Details</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-800">
                  {liveEvents.map(event => (
                    <tr key={event._stableId} className="bg-gray-950 hover:bg-gray-900/80">
                      <td className="whitespace-nowrap px-3 py-2 text-xs tabular-nums text-gray-500">
                        {event.timeStart ? formatHistoryTime(event.timeStart) : '—'}
                      </td>
                      <td className="px-3 py-2 text-xs font-medium text-green-400">
                        {event.eventType?.replaceAll('_', ' ') ?? '—'}
                      </td>
                      <td className="px-3 py-2 text-xs font-mono text-gray-300">{event.from ?? '—'}</td>
                      <td className="px-3 py-2 text-xs font-mono text-gray-400">{event.to ?? '—'}</td>
                      <td className="max-w-sm truncate px-3 py-2 text-xs text-gray-500">{event.details ?? ''}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="rounded-2xl border border-gray-800 bg-gray-900/60">
          <div className="border-b border-gray-800 px-4 py-3">
            <div className="text-sm font-semibold text-white">Message History</div>
            <div className="text-xs text-gray-500">Latest decoded messages retained by the processing chain.</div>
          </div>
          {messageHistory.length === 0 ? (
            <EmptyHistory message="No retained decoded messages for this channel yet." />
          ) : (
            <div className="max-h-112 space-y-3 overflow-auto p-4">
              {keyedMessages.map(({ message, stableKey }) => (
                <MessageCard key={stableKey} message={message} />
              ))}
            </div>
          )}
        </section>

      </div>

      <ChannelEditor
        key={channel.uuid ?? String(channel.id)}
        channel={channel}
        initiallyOpen={shouldOpenEditor}
        isDirtyRef={editorIsDirtyRef}
      />
    </div>
  )
}

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex items-center px-4 py-3 text-sm">
      <span className="w-32 text-gray-500 shrink-0">{label}</span>
      <span className="text-white">{children}</span>
    </div>
  )
}

function EmptyHistory({ message }: { message: string }) {
  return <div className="p-6 text-sm text-gray-500">{message}</div>
}

function SignalQualityPanel({ signal }: { signal: SignalQualityDTO }) {
  const power = signal.powerDb
  const peak = signal.peakPowerDb
  const squelch = signal.squelchThresholdDb

  // Map dB range [-120, 0] to percentage [0, 100]
  const dbToPercent = (db: number) => Math.max(0, Math.min(100, ((db + 120) / 120) * 100))
  const powerPct = dbToPercent(power)
  const peakPct = dbToPercent(peak)
  const squelchPct = dbToPercent(squelch)

  const aboveSquelch = power > squelch
  const barColor = aboveSquelch ? 'bg-green-500' : 'bg-red-500'

  return (
    <div className="rounded-lg border border-gray-800 bg-gray-900 p-4">
      <div className="flex items-center justify-between mb-3">
        <div className="text-sm font-semibold text-white">Signal Quality</div>
        <div className="flex items-center gap-3 text-xs text-gray-400">
          <span>Auto Track: {signal.squelchAutoTrack ? 'On' : 'Off'}</span>
          <span className={`inline-flex items-center gap-1.5 ${aboveSquelch ? 'text-green-400' : 'text-red-400'}`}>
            <span className={`w-2 h-2 rounded-full ${aboveSquelch ? 'bg-green-400' : 'bg-red-400'}`} />
            {aboveSquelch ? 'Unsquelched' : 'Squelched'}
          </span>
        </div>
      </div>

      {/* Power meter bar */}
      <div className="relative h-4 rounded-full bg-gray-800 overflow-hidden mb-2">
        <div
          className={`absolute inset-y-0 left-0 rounded-full transition-all duration-200 ${barColor}`}
          style={{ width: `${powerPct}%` }}
        />
        {/* Peak marker */}
        <div
          className="absolute inset-y-0 w-0.5 bg-yellow-400 transition-all duration-200"
          style={{ left: `${peakPct}%` }}
        />
        {/* Squelch threshold marker */}
        <div
          className="absolute inset-y-0 w-0.5 bg-white/50"
          style={{ left: `${squelchPct}%` }}
        />
      </div>

      <div className="flex items-center justify-between text-xs tabular-nums">
        <span className="text-gray-400">
          Power: <span className="text-white font-mono">{power.toFixed(1)} dB</span>
        </span>
        <span className="text-gray-400">
          Peak: <span className="text-yellow-400 font-mono">{peak.toFixed(1)} dB</span>
        </span>
        <span className="text-gray-400">
          Squelch: <span className="text-gray-300 font-mono">{squelch.toFixed(1)} dB</span>
        </span>
      </div>
    </div>
  )
}

function MessageCard({ message }: { message: MessageHistoryDTO }) {
  return (
    <div className="rounded-xl border border-gray-800 bg-gray-950 p-3">
      <div className="mb-2 flex items-center justify-between gap-3 text-xs text-gray-500">
        <span>{formatHistoryTime(message.timestamp)}</span>
        <span>{message.protocol ?? 'Unknown protocol'}</span>
      </div>
      <div className="mb-2 text-sm text-gray-200">{message.summary}</div>
      <div className="flex flex-wrap gap-2 text-[11px]">
        <span className={`rounded-full px-2 py-1 ${message.valid ? 'bg-emerald-950 text-emerald-300' : 'bg-red-950 text-red-300'}`}>
          {message.valid ? 'Valid' : 'Invalid'}
        </span>
        <span className="rounded-full bg-gray-900 px-2 py-1 text-gray-400">Timeslot {message.timeslot}</span>
      </div>
      {message.identifiers.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {message.identifiers.map((identifier, index) => (
            <span key={`${identifier}-${index}`} className="rounded-full border border-gray-800 px-2 py-1 text-[11px] text-gray-400">
              {identifier}
            </span>
          ))}
        </div>
      )}
    </div>
  )
}

function DecoderConfigFields({
  decoderType,
  config,
  onChange,
}: {
  decoderType: string
  config: Record<string, unknown>
  onChange: (key: string, value: unknown) => void
}) {
  const BW_OPTIONS = ['BW_3_0', 'BW_6_0', 'BW_8_3', 'BW_10_0', 'BW_12_5', 'BW_15_0', 'BW_20_0', 'BW_25_0']
  const inputCls = 'w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm'

  if (decoderType === 'P25_PHASE1') return (
    <>
      <Field label="Traffic Pool Size">
        <input type="number" value={String(config.trafficChannelPoolSize ?? 20)} onChange={e => onChange('trafficChannelPoolSize', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Modulation">
        <select value={String(config.modulation ?? 'C4FM')} onChange={e => onChange('modulation', e.target.value)} className={inputCls}>
          <option value="C4FM">Normal (C4FM)</option>
          <option value="CQPSK">Simulcast (LSM)</option>
        </select>
      </Field>
      <Field label="Ignore Data Calls">
        <input type="checkbox" checked={!!config.ignoreDataCalls} onChange={e => onChange('ignoreDataCalls', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
    </>
  )

  if (decoderType === 'P25_PHASE2') return (
    <>
      <Field label="Traffic Pool Size">
        <input type="number" value={String(config.trafficChannelPoolSize ?? 20)} onChange={e => onChange('trafficChannelPoolSize', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Auto-Detect Scramble">
        <input type="checkbox" checked={!!config.autoDetectScrambleParameters} onChange={e => onChange('autoDetectScrambleParameters', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
      <Field label="Ignore Data Calls">
        <input type="checkbox" checked={!!config.ignoreDataCalls} onChange={e => onChange('ignoreDataCalls', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
    </>
  )

  if (decoderType === 'DMR') return (
    <>
      <Field label="Traffic Pool Size">
        <input type="number" value={String(config.trafficChannelPoolSize ?? 20)} onChange={e => onChange('trafficChannelPoolSize', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Ignore Data Calls">
        <input type="checkbox" checked={!!config.ignoreDataCalls} onChange={e => onChange('ignoreDataCalls', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
      <Field label="Ignore CRC Checksums">
        <input type="checkbox" checked={!!config.ignoreCRCChecksums} onChange={e => onChange('ignoreCRCChecksums', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
      <Field label="Compressed Talkgroups">
        <input type="checkbox" checked={!!config.useCompressedTalkgroups} onChange={e => onChange('useCompressedTalkgroups', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
    </>
  )

  if (decoderType === 'MPT1327') return (
    <>
      <Field label="Channel Map">
        <input value={String(config.channelMapName ?? '')} onChange={e => onChange('channelMapName', e.target.value)} className={inputCls} />
      </Field>
      <Field label="Sync">
        <select value={String(config.sync ?? 'NORMAL')} onChange={e => onChange('sync', e.target.value)} className={inputCls}>
          <option value="NORMAL">Normal</option>
          <option value="FRENCH">French</option>
        </select>
      </Field>
      <Field label="Call Timeout (s)">
        <input type="number" value={String(config.callTimeoutSeconds ?? 30)} onChange={e => onChange('callTimeoutSeconds', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Traffic Pool Size">
        <input type="number" value={String(config.trafficChannelPoolSize ?? 20)} onChange={e => onChange('trafficChannelPoolSize', Number(e.target.value))} className={inputCls} />
      </Field>
    </>
  )

  if (decoderType === 'LTR' || decoderType === 'LTR_NET') return (
    <Field label="Message Direction">
      <select value={String(config.messageDirection ?? 'OSW')} onChange={e => onChange('messageDirection', e.target.value)} className={inputCls}>
        <option value="OSW">OSW</option>
        <option value="ISW">ISW</option>
      </select>
    </Field>
  )

  if (decoderType === 'NBFM') return (
    <>
      <Field label="Bandwidth">
        <select value={String(config.bandwidth ?? 'BW_12_5')} onChange={e => onChange('bandwidth', e.target.value)} className={inputCls}>
          {BW_OPTIONS.map(bw => <option key={bw} value={bw}>{bw.replace('BW_', '').replace('_', '.')} kHz</option>)}
        </select>
      </Field>
      <Field label="Talkgroup">
        <input type="number" value={String(config.talkgroup ?? 1)} onChange={e => onChange('talkgroup', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Audio Filter">
        <input type="checkbox" checked={!!config.audioFilter} onChange={e => onChange('audioFilter', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
    </>
  )

  if (decoderType === 'AM') return (
    <>
      <Field label="Bandwidth">
        <select value={String(config.bandwidth ?? 'BW_25_0')} onChange={e => onChange('bandwidth', e.target.value)} className={inputCls}>
          {BW_OPTIONS.map(bw => <option key={bw} value={bw}>{bw.replace('BW_', '').replace('_', '.')} kHz</option>)}
        </select>
      </Field>
      <Field label="Talkgroup">
        <input type="number" value={String(config.talkgroup ?? 1)} onChange={e => onChange('talkgroup', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Squelch Threshold">
        <input type="number" value={String(config.squelchThreshold ?? -78)} onChange={e => onChange('squelchThreshold', Number(e.target.value))} className={inputCls} />
      </Field>
      <Field label="Auto Track Squelch">
        <input type="checkbox" checked={!!config.squelchAutoTrack} onChange={e => onChange('squelchAutoTrack', e.target.checked)} className="w-4 h-4 mt-1" />
      </Field>
    </>
  )

  return null
}

function CheckboxGroup({
  label,
  options,
  selected,
  onChange,
}: {
  label: string
  options: string[]
  selected: string[]
  onChange: (values: string[]) => void
}) {
  const toggle = (opt: string) => {
    const next = selected.includes(opt) ? selected.filter(x => x !== opt) : [...selected, opt]
    onChange(next)
  }
  return (
    <div className="col-span-2">
      <label className="block text-xs text-gray-400 mb-1">{label}</label>
      <div className="flex flex-wrap gap-x-4 gap-y-1">
        {options.map(opt => (
          <label key={opt} className="flex items-center gap-1.5 text-sm text-gray-300 cursor-pointer">
            <input
              type="checkbox"
              checked={selected.includes(opt)}
              onChange={() => toggle(opt)}
              className="w-3.5 h-3.5"
            />
            {opt}
          </label>
        ))}
      </div>
    </div>
  )
}

function ChannelEditor({
  channel,
  initiallyOpen,
  isDirtyRef,
}: {
  channel: ChannelDTO
  initiallyOpen?: boolean
  isDirtyRef: React.MutableRefObject<boolean>
}) {
  const queryClient = useQueryClient()
  const { options: channelTypeOptions } = useChannelTypeOptions()
  const { data: tuners = [] } = useQuery({
    queryKey: ['tuners'],
    queryFn: tunersApi.getAll,
    staleTime: 10_000,
  })
  const [open, setOpen] = useState(initiallyOpen ?? false)
  const [loadingDecoderDefaults, setLoadingDecoderDefaults] = useState(false)
  const [editorNavConfirmOpen, setEditorNavConfirmOpen] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const decoderDefaultsRequestRef = useRef(0)
  const canEdit = !!channel.uuid
  const preferredTunerListId = useMemo(
    () => `channel-preferred-tuner-${channel.uuid ?? 'draft'}`,
    [channel.uuid],
  )
  const tunerNames = useMemo(
    () => Array.from(new Set(tuners.map(tuner => tuner.name).filter(name => name.trim().length > 0))).sort((left, right) => left.localeCompare(right)),
    [tuners],
  )
  const [draft, setDraft] = useState<ChannelEditorDraft>(() => createChannelEditorDraft(channel))

  useEffect(() => {
    if (!open) {
      setDraft(createChannelEditorDraft(channel))
      setFormError(null)
    }
  }, [channel, open])

  const updateMutation = useMutation({
    mutationFn: (req: ChannelRequest) => {
      if (!channel.uuid) throw new Error('Channel has no UUID — save not possible')
      return channelsApi.update(channel.uuid, req)
    },
    onMutate: () => setFormError(null),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['channels'] })
      setOpen(false)
    },
    onError: (error) => {
      setFormError(getApiErrorMessage(error, 'Failed to save channel.'))
    },
  })

  const handleDecoderTypeChange = async (newType: string) => {
    const decoderType = newType.trim()

    setDraft(current => ({
      ...current,
      decoderType,
      decoderConfig: decoderType ? {} : {},
    }))
    setFormError(null)

    if (!decoderType) {
      setLoadingDecoderDefaults(false)
      return
    }

    const requestId = decoderDefaultsRequestRef.current + 1
    decoderDefaultsRequestRef.current = requestId
    setLoadingDecoderDefaults(true)

    try {
      const defaults = await channelsApi.getDecoderDefaults(decoderType)
      if (decoderDefaultsRequestRef.current === requestId) {
        setDraft(current => (
          current.decoderType === decoderType
            ? { ...current, decoderConfig: defaults }
            : current
        ))
      }
    } catch (error) {
      console.warn(
        `ChannelDetail: failed loading decoder defaults for ${decoderType}, keeping an empty config until the backend can supply authoritative defaults`,
        error,
      )
      if (decoderDefaultsRequestRef.current === requestId) {
        setDraft(current => (
          current.decoderType === decoderType
            ? { ...current, decoderConfig: {} }
            : current
        ))
      }
    } finally {
      if (decoderDefaultsRequestRef.current === requestId) {
        setLoadingDecoderDefaults(false)
      }
    }
  }

  const handleConfigChange = (key: string, value: unknown) => {
    setDraft(current => ({ ...current, decoderConfig: { ...current.decoderConfig, [key]: value } }))
    setFormError(null)
  }

  // Dirty detection: compare current form against channel's persisted values.
  const isDirty = open && !compareDraftToChannel(draft, channel)

  useEffect(() => {
    // Keep a ref so the blocker function reads the current value at navigation time,
    // not the stale closure value from the last render.
    isDirtyRef.current = open && isDirty
  }, [isDirty, open])

  const blocker = useBlocker(() => isDirtyRef.current)

  useEffect(() => {
    if (blocker.state === 'blocked') {
      setEditorNavConfirmOpen(true)
      return
    }
    setEditorNavConfirmOpen(false)
  }, [blocker.state])

  function confirmBlockedNavigation() {
    if (blocker.state === 'blocked') {
      blocker.proceed()
    }
    setEditorNavConfirmOpen(false)
  }

  function cancelBlockedNavigation() {
    if (blocker.state === 'blocked') {
      blocker.reset()
    }
    setEditorNavConfirmOpen(false)
  }

  if (!canEdit) {
    return <p className="text-sm text-gray-500">This channel cannot be edited from the web console until it has a UUID.</p>
  }

  if (!open) {
    return (
      <button
        onClick={() => setOpen(true)}
        className="px-4 py-2 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
      >
        Edit Channel
      </button>
    )
  }

  return (
    <>
      <div className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-4">
      <h2 className="text-white font-semibold">Edit Channel</h2>
      {formError && <p className="text-red-400 text-sm">{formError}</p>}

      <div className="grid grid-cols-2 gap-3">
        <Field label="Name">
          <input
            value={draft.name}
            onChange={e => {
              setDraft(current => ({ ...current, name: e.target.value }))
              setFormError(null)
            }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Decoder Type">
          <select
            value={draft.decoderType}
            onChange={e => { void handleDecoderTypeChange(e.target.value) }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          >
            <option value="">— None —</option>
            {channelTypeOptions.decoderTypes.map(dt => <option key={dt} value={dt}>{dt}</option>)}
          </select>
          {loadingDecoderDefaults && <p className="mt-1 text-xs text-gray-500">Loading decoder defaults…</p>}
        </Field>
        <Field label="Frequencies (Hz)">
          <div>
            <textarea
              value={draft.frequencyListText}
              onChange={e => {
                setDraft(current => ({ ...current, frequencyListText: e.target.value }))
                setFormError(null)
              }}
              rows={Math.min(6, Math.max(3, draft.frequencyListText.split('\n').length || 3))}
              placeholder="851012500\n851262500"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
            <p className="mt-1 text-xs text-gray-500">Enter one frequency per line, or separate frequencies with commas.</p>
          </div>
        </Field>
        <Field label="System">
          <input
            value={draft.system}
            onChange={e => {
              setDraft(current => ({ ...current, system: e.target.value }))
              setFormError(null)
            }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Site">
          <input
            value={draft.site}
            onChange={e => {
              setDraft(current => ({ ...current, site: e.target.value }))
              setFormError(null)
            }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Alias List">
          <input
            value={draft.aliasListName}
            onChange={e => {
              setDraft(current => ({ ...current, aliasListName: e.target.value }))
              setFormError(null)
            }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Preferred Tuner">
          <div>
            <input
              list={preferredTunerListId}
              value={draft.preferredTuner}
              onChange={e => {
                setDraft(current => ({ ...current, preferredTuner: e.target.value }))
                setFormError(null)
              }}
              placeholder="Any eligible tuner"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
            {tunerNames.length > 0 && (
              <datalist id={preferredTunerListId}>
                {tunerNames.map(tunerName => <option key={tunerName} value={tunerName} />)}
              </datalist>
            )}
            <p className="mt-1 text-xs text-gray-500">Optional. Leave blank to let the scheduler choose any eligible tuner.</p>
          </div>
        </Field>
        <Field label="Preferred Frequency (Hz)">
          <input
            type="number"
            value={draft.preferredFrequencyHz}
            onChange={e => {
              setDraft(current => ({ ...current, preferredFrequencyHz: e.target.value }))
              setFormError(null)
            }}
            placeholder="Optional for multi-frequency channels"
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Rotation Delay (ms)">
          <input
            type="number"
            value={draft.frequencyRotationDelayMs}
            onChange={e => {
              setDraft(current => ({ ...current, frequencyRotationDelayMs: e.target.value }))
              setFormError(null)
            }}
            placeholder="Optional for multi-frequency channels"
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Auto Start">
          <input
            type="checkbox"
            checked={draft.autoStart}
            onChange={e => {
              setDraft(current => ({ ...current, autoStart: e.target.checked }))
              setFormError(null)
            }}
            className="w-4 h-4 mt-1"
          />
        </Field>
        <Field label="Auto Start Order">
          <div>
            <input
              type="number"
              value={draft.autoStartOrder}
              onChange={e => {
                setDraft(current => ({ ...current, autoStartOrder: e.target.value }))
                setFormError(null)
              }}
              placeholder="Leave blank for default order"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
            <p className="mt-1 text-xs text-gray-500">Leave blank to use the default startup order. Lower values start earlier.</p>
          </div>
        </Field>

        {draft.decoderType && (
          <DecoderConfigFields
            decoderType={draft.decoderType}
            config={draft.decoderConfig}
            onChange={handleConfigChange}
          />
        )}

        <CheckboxGroup
          label="Auxiliary Decoders"
          options={channelTypeOptions.auxiliaryDecoders}
          selected={draft.auxiliaryDecoders}
          onChange={v => {
            setDraft(current => ({ ...current, auxiliaryDecoders: v }))
            setFormError(null)
          }}
        />
        <CheckboxGroup
          label="Recording Types"
          options={channelTypeOptions.recordingTypes}
          selected={draft.recordingTypes}
          onChange={v => {
            setDraft(current => ({ ...current, recordingTypes: v }))
            setFormError(null)
          }}
        />
        <CheckboxGroup
          label="Event Log Types"
          options={channelTypeOptions.eventLogTypes}
          selected={draft.eventLogTypes}
          onChange={v => {
            setDraft(current => ({ ...current, eventLogTypes: v }))
            setFormError(null)
          }}
        />
      </div>

      <div className="flex gap-2 pt-1">
        <button
          onClick={() => {
            const result = buildChannelRequestFromDraft(draft)
            if (!result.request || result.error) {
              setFormError(result.error ?? 'Failed to build channel request.')
              return
            }

            updateMutation.mutate(result.request)
          }}
          disabled={updateMutation.isPending}
          className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50"
        >
          {updateMutation.isPending ? 'Saving…' : 'Save'}
        </button>
        <button
          onClick={() => setOpen(false)}
          className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
        >
          Cancel
        </button>
      </div>
    </div>
    {editorNavConfirmOpen && blocker.state === 'blocked' && (
      <ConfirmationModal
        title="Discard unsaved changes?"
        description="You have unsaved channel edits. Leave without saving?"
        confirmLabel="Leave page"
        cancelLabel="Stay"
        onConfirm={confirmBlockedNavigation}
        onCancel={cancelBlockedNavigation}
      />
    )}
  </>
  )
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <label className="block text-xs text-gray-400 mb-1">{label}</label>
      {children}
    </div>
  )
}
