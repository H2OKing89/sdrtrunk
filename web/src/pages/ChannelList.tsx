import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { channelsApi, getApiErrorMessage, tunersApi, type ChannelDTO, type ChannelRequest } from '../api/client'
import { useChannelTypeOptions } from '../hooks/useChannelTypeOptions'
import { PlaylistEditorTabs } from '../components/PlaylistEditorTabs'

const DECODER_TYPE_LABELS: Record<string, string> = {
  AM: 'AM',
  DMR: 'DMR',
  D_STAR: 'D-STAR',
  DSTAR: 'D-STAR',
  LTR: 'LTR',
  LTR_NET: 'LTR Net',
  MPT1327: 'MPT-1327',
  NBFM: 'NBFM',
  NXDN: 'NXDN',
  PASSPORT: 'Passport',
  P25_PHASE1: 'P25 Phase 1',
  P25_PHASE2: 'P25 Phase 2',
  TETRA: 'TETRA',
}

function formatDecoderTypeLabel(decoderType: string) {
  return DECODER_TYPE_LABELS[decoderType] ?? decoderType
}

function getChannelRouteSignature(channel: ChannelDTO) {
  return JSON.stringify({
    name: channel.name ?? null,
    system: channel.system ?? null,
    site: channel.site ?? null,
    decoderType: channel.decoderType ?? null,
    frequencies: channel.frequencyList ?? [],
    enabled: channel.enabled,
    processing: channel.processing,
    aliasListName: channel.aliasListName ?? null,
  })
}

function hashChannelRouteSignature(signature: string) {
  let hash = 0

  for (let index = 0; index < signature.length; index += 1) {
    hash = ((hash << 5) - hash) + signature.charCodeAt(index)
    hash |= 0
  }

  return Math.abs(hash).toString(36)
}

function deriveGeneratedRouteIds(channels: ChannelDTO[]) {
  const routeIds = new Map<string, string>()
  const usedRouteIds = new Set<string>()
  const warnings: Array<{ signature: string; generatedRouteId: string; channel: ChannelDTO }> = []

  for (const channel of channels) {
    if (channel.uuid || channel.id != null) {
      continue
    }

    const signature = getChannelRouteSignature(channel)
    let generatedRouteId = routeIds.get(signature)

    if (!generatedRouteId) {
      const baseRouteId = `generated-${hashChannelRouteSignature(signature)}`
      generatedRouteId = baseRouteId
      let suffix = 1

      while (usedRouteIds.has(generatedRouteId)) {
        generatedRouteId = `${baseRouteId}-${suffix}`
        suffix += 1
      }

      routeIds.set(signature, generatedRouteId)
      usedRouteIds.add(generatedRouteId)
      warnings.push({ signature, generatedRouteId, channel })
    }
  }

  return { routeIds, usedRouteIds, warnings }
}

interface CreateChannelDraft {
  name: string
  system: string
  site: string
  aliasListName: string
  decoderType: string
  frequencyListText: string
  preferredTuner: string
  preferredFrequencyHz: string
  frequencyRotationDelayMs: string
  autoStart: boolean
  autoStartOrder: string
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

function buildChannelCreateRequest(draft: CreateChannelDraft): { request?: ChannelRequest; error?: string } {
  const name = draft.name.trim()
  if (!name) {
    return { error: 'Name is required.' }
  }

  const decoderType = draft.decoderType.trim()
  if (!decoderType) {
    return { error: 'Decoder Type is required.' }
  }

  const frequencies = parseFrequencyListInput(draft.frequencyListText)
  if (frequencies.error || !frequencies.values || frequencies.values.length === 0) {
    return { error: frequencies.error ?? 'At least one frequency is required.' }
  }

  const preferredFrequency = parseOptionalPositiveInteger(draft.preferredFrequencyHz, 'Preferred frequency')
  if (preferredFrequency.error) {
    return { error: preferredFrequency.error }
  }

  const rotationDelay = parseOptionalPositiveInteger(draft.frequencyRotationDelayMs, 'Rotation delay')
  if (rotationDelay.error) {
    return { error: rotationDelay.error }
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
      decoderType,
      frequencyHz: frequencies.values[0],
      frequencyList: frequencies.values,
      preferredTuner: draft.preferredTuner.trim(),
      preferredFrequencyHz: preferredFrequency.value,
      frequencyRotationDelayMs: rotationDelay.value,
      autoStart: draft.autoStart,
      autoStartOrder: autoStartOrder.clear ? 0 : autoStartOrder.value,
    },
  }
}

export function ChannelList() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [showCreate, setShowCreate] = useState(false)
  const [createFormResetKey, setCreateFormResetKey] = useState(0)
  const [createError, setCreateError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [viewFilter, setViewFilter] = useState<'all' | 'playing' | 'autostart'>('all')
  const generatedRouteIdsRef = useRef<Map<string, string>>(new Map())
  const usedGeneratedRouteIdsRef = useRef<Set<string>>(new Set())
  const warnedMissingIdSignaturesRef = useRef<Set<string>>(new Set())
  const { options: channelTypeOptions } = useChannelTypeOptions()

  const { data: channels = [], isPending, error } = useQuery({
    queryKey: ['channels'],
    queryFn: channelsApi.getAll,
    staleTime: 5_000,
    refetchInterval: 10_000,
  })

  const derivedGeneratedRouteIds = useMemo(
    () => deriveGeneratedRouteIds(channels),
    [channels],
  )

  const filteredChannels = useMemo(
    () => channels.filter(ch => {
      if (viewFilter === 'playing' && !ch.processing) return false
      if (viewFilter === 'autostart' && !ch.autoStart) return false
      if (search.trim()) {
        const q = search.toLowerCase()
        return [ch.name, ch.system, ch.site, ch.decoderType].some(v => v?.toLowerCase().includes(q))
      }
      return true
    }),
    [channels, search, viewFilter],
  )

  useEffect(() => {
    generatedRouteIdsRef.current = derivedGeneratedRouteIds.routeIds
    usedGeneratedRouteIdsRef.current = derivedGeneratedRouteIds.usedRouteIds

    for (const warning of derivedGeneratedRouteIds.warnings) {
      if (warnedMissingIdSignaturesRef.current.has(warning.signature)) {
        continue
      }

      warnedMissingIdSignaturesRef.current.add(warning.signature)
      console.warn('ChannelList: channel missing both uuid and id; using stable generated route id', {
        generatedRouteId: warning.generatedRouteId,
        channel: warning.channel,
      })
    }
  }, [derivedGeneratedRouteIds])

  const createMutation = useMutation({
    mutationFn: (req: ChannelRequest) => channelsApi.create(req),
    onMutate: () => setCreateError(null),
    onSuccess: (createdChannel) => {
      void queryClient.invalidateQueries({ queryKey: ['channels'] })

      const channelRouteId = createdChannel.uuid ?? (createdChannel.id != null ? String(createdChannel.id) : null)
      if (!channelRouteId) {
        console.error('ChannelList: created channel missing both uuid and id', createdChannel)
        setCreateError('Channel was created but returned no identifier. Refresh and open it from the list.')
        return
      }

      setShowCreate(false)
      setCreateFormResetKey(current => current + 1)

      void navigate(`/channels/${channelRouteId}`, { state: { openEditor: true } })
    },
    onError: (error: unknown) => {
      setCreateError(getApiErrorMessage(error, 'Failed to create channel.'))
    },
  })

  if (isPending) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load channels</p>

  return (
    <>
      <PlaylistEditorTabs />
      <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Channels</h1>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">{filteredChannels.length} / {channels.length}</span>
          <button
            onClick={() => {
              setCreateError(null)
              setShowCreate((isOpen) => {
                if (isOpen) {
                  setCreateFormResetKey(current => current + 1)
                }
                return !isOpen
              })
            }}
            className="px-3 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
          >
            {showCreate ? 'Cancel' : '+ New Channel'}
          </button>
        </div>
      </div>

      <div className="flex items-center gap-3">
        <input
          type="search"
          placeholder="Search channels…"
          value={search}
          onChange={e => setSearch(e.target.value)}
          className="flex-1 bg-gray-800 border border-gray-700 rounded px-3 py-1.5 text-sm text-white placeholder-gray-500 focus:outline-none focus:border-blue-500"
        />
        <div className="flex rounded overflow-hidden border border-gray-700">
          {(['all', 'playing', 'autostart'] as const).map(f => (
            <button
              key={f}
              onClick={() => setViewFilter(f)}
              className={`px-3 py-1.5 text-sm ${viewFilter === f ? 'bg-blue-700 text-white' : 'bg-gray-800 text-gray-400 hover:text-white'}`}
            >
              {f === 'all' ? 'All' : f === 'playing' ? 'Playing' : 'Auto-Start'}
            </button>
          ))}
        </div>
      </div>

      {showCreate && (
        <CreateChannelForm
          key={`create-form-${createFormResetKey}`}
          decoderTypes={channelTypeOptions.decoderTypes}
          onCreate={req => createMutation.mutate(req)}
          isPending={createMutation.isPending}
          error={createError}
        />
      )}

      <div className="overflow-x-auto rounded-lg border border-gray-800">
        <table className="w-full text-sm">
          <thead className="bg-gray-900 text-gray-400 uppercase text-xs tracking-wide">
            <tr>
              <th className="px-4 py-3 text-left">Name</th>
              <th className="px-4 py-3 text-left">System / Site</th>
              <th className="px-4 py-3 text-left">Decoder</th>
              <th className="px-4 py-3 text-left">Frequency</th>
              <th className="px-4 py-3 text-left">State</th>
              <th className="px-4 py-3 text-center">Auto-Start</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-800">
            {filteredChannels.map((ch) => {
              let channelRouteId = ch.uuid ?? (ch.id != null ? String(ch.id) : null)

              if (!channelRouteId) {
                const signature = getChannelRouteSignature(ch)
                channelRouteId = derivedGeneratedRouteIds.routeIds.get(signature)
                  ?? `generated-${hashChannelRouteSignature(signature)}`
              }

              return (
                <ChannelRow key={`channel-${channelRouteId}`} channel={ch} onClick={() => {
                  void navigate(`/channels/${channelRouteId}`)
                }} />
              )
            })}
            {filteredChannels.length === 0 && (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-center text-gray-500">
                  {channels.length === 0 ? 'No channels configured' : 'No channels match filter'}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
      </div>
    </>
  )
}

function ChannelRow({ channel: ch, onClick }: { channel: ChannelDTO; onClick: () => void }) {
  const freqMhz = Array.isArray(ch.frequencyList) && ch.frequencyList.length > 0
    ? `${(ch.frequencyList[0] / 1_000_000).toFixed(4)} MHz${ch.frequencyList.length > 1 ? ` (+${ch.frequencyList.length - 1})` : ''}`
    : '—'

  const decoderLabel = ch.decoderType ? formatDecoderTypeLabel(ch.decoderType) : '—'
  const systemSite = [ch.system, ch.site].filter(Boolean).join(' / ') || '—'

  return (
    <tr
      className="bg-gray-950 hover:bg-gray-900 transition-colors cursor-pointer"
      onClick={onClick}
    >
      <td className="px-4 py-3 text-white font-medium">{ch.name}</td>
      <td className="px-4 py-3 text-gray-400">{systemSite}</td>
      <td className="px-4 py-3 text-gray-400">{decoderLabel}</td>
      <td className="px-4 py-3 text-gray-400">{freqMhz}</td>
      <td className="px-4 py-3">
        {ch.processing ? (
          <span className="inline-flex items-center gap-1 text-green-400">
            <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
            Active
          </span>
        ) : (
          <span className="text-gray-500">Idle</span>
        )}
      </td>
      <td className="px-4 py-3 text-center">
        {ch.autoStart ? (
          <span className="text-green-400" title="Auto-Start enabled">✓</span>
        ) : (
          <span className="text-gray-600">—</span>
        )}
      </td>
    </tr>
  )
}

function CreateChannelForm({
  decoderTypes,
  onCreate,
  isPending,
  error,
}: {
  decoderTypes: string[]
  onCreate: (req: ChannelRequest) => void
  isPending: boolean
  error: string | null
}) {
  const { data: tuners = [] } = useQuery({
    queryKey: ['tuners'],
    queryFn: tunersApi.getAll,
    staleTime: 10_000,
  })
  const [form, setForm] = useState<CreateChannelDraft>({
    name: '',
    system: '',
    site: '',
    aliasListName: '',
    decoderType: '',
    frequencyListText: '',
    preferredTuner: '',
    preferredFrequencyHz: '',
    frequencyRotationDelayMs: '',
    autoStart: false,
    autoStartOrder: '',
  })
  const [formError, setFormError] = useState<string | null>(null)
  const preferredTunerListId = 'create-channel-preferred-tuner'
  const tunerNames = useMemo(
    () => Array.from(new Set(tuners.map(tuner => tuner.name).filter(name => name.trim().length > 0))).sort((left, right) => left.localeCompare(right)),
    [tuners],
  )

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    const result = buildChannelCreateRequest(form)

    if (!result.request || result.error) {
      setFormError(result.error ?? 'Failed to build create request.')
      return
    }

    setFormError(null)
    onCreate(result.request)
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-3"
    >
      <h2 className="text-white font-semibold text-sm">New Channel</h2>
      {(formError || error) && <p className="text-red-400 text-sm">{formError || error}</p>}
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label htmlFor="channel-name" className="block text-xs text-gray-400 mb-1">Name *</label>
          <input
            id="channel-name"
            required
            aria-required="true"
            value={form.name}
            onChange={e => { setForm(f => ({ ...f, name: e.target.value })); setFormError(null) }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div>
          <label htmlFor="decoder-type" className="block text-xs text-gray-400 mb-1">Decoder Type *</label>
          <select
            id="decoder-type"
            required
            aria-required="true"
            value={form.decoderType}
            onChange={e => { setForm(f => ({ ...f, decoderType: e.target.value })); setFormError(null) }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          >
            <option value="">— None —</option>
            {decoderTypes.map(decoderType => (
              <option key={decoderType} value={decoderType}>{formatDecoderTypeLabel(decoderType)}</option>
            ))}
          </select>
        </div>
        <div className="col-span-2">
          <label htmlFor="channel-frequency-list" className="block text-xs text-gray-400 mb-1">Frequencies (Hz) *</label>
          <textarea
            id="channel-frequency-list"
            required
            aria-required="true"
            value={form.frequencyListText}
            onChange={e => { setForm(f => ({ ...f, frequencyListText: e.target.value })); setFormError(null) }}
            rows={3}
            placeholder="851012500\n851262500"
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
          <p className="mt-1 text-xs text-gray-500">Enter one frequency per line, or separate frequencies with commas.</p>
        </div>
        <div>
          <label htmlFor="channel-system" className="block text-xs text-gray-400 mb-1">System</label>
          <input
            id="channel-system"
            value={form.system}
            onChange={e => setForm(f => ({ ...f, system: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div>
          <label htmlFor="channel-site" className="block text-xs text-gray-400 mb-1">Site</label>
          <input
            id="channel-site"
            value={form.site}
            onChange={e => setForm(f => ({ ...f, site: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div>
          <label htmlFor="channel-alias-list" className="block text-xs text-gray-400 mb-1">Alias List</label>
          <input
            id="channel-alias-list"
            value={form.aliasListName}
            onChange={e => setForm(f => ({ ...f, aliasListName: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div>
          <label htmlFor="channel-preferred-tuner" className="block text-xs text-gray-400 mb-1">Preferred Tuner</label>
          <input
            id="channel-preferred-tuner"
            list={preferredTunerListId}
            value={form.preferredTuner}
            onChange={e => { setForm(f => ({ ...f, preferredTuner: e.target.value })); setFormError(null) }}
            placeholder="Any eligible tuner"
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
          {tunerNames.length > 0 && (
            <datalist id={preferredTunerListId}>
              {tunerNames.map(tunerName => <option key={tunerName} value={tunerName} />)}
            </datalist>
          )}
        </div>
        <div>
          <label htmlFor="channel-preferred-frequency" className="block text-xs text-gray-400 mb-1">Preferred Frequency (Hz)</label>
          <input
            id="channel-preferred-frequency"
            type="number"
            min="1"
            value={form.preferredFrequencyHz}
            onChange={e => { setForm(f => ({ ...f, preferredFrequencyHz: e.target.value })); setFormError(null) }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div>
          <label htmlFor="channel-rotation-delay" className="block text-xs text-gray-400 mb-1">Rotation Delay (ms)</label>
          <input
            id="channel-rotation-delay"
            type="number"
            min="1"
            value={form.frequencyRotationDelayMs}
            onChange={e => { setForm(f => ({ ...f, frequencyRotationDelayMs: e.target.value })); setFormError(null) }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div>
          <label htmlFor="channel-autostart-order" className="block text-xs text-gray-400 mb-1">Auto-Start Order</label>
          <input
            id="channel-autostart-order"
            type="number"
            min="1"
            value={form.autoStartOrder}
            onChange={e => { setForm(f => ({ ...f, autoStartOrder: e.target.value })); setFormError(null) }}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </div>
        <div className="col-span-2 rounded-lg border border-gray-800 bg-gray-950 px-3 py-3">
          <label className="flex items-start gap-3 text-sm text-white">
            <input
              type="checkbox"
              checked={form.autoStart}
              onChange={e => { setForm(f => ({ ...f, autoStart: e.target.checked })); setFormError(null) }}
              className="mt-0.5 h-4 w-4 rounded border-gray-600 bg-gray-900 text-blue-500"
            />
            <span>
              <span className="block font-medium">Auto-start channel</span>
              <span className="mt-1 block text-xs text-gray-500">Enable this if the channel should start automatically when the application comes up.</span>
            </span>
          </label>
        </div>
      </div>
      <button
        type="submit"
        disabled={isPending}
        className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50"
      >
        {isPending ? 'Creating…' : 'Create Channel'}
      </button>
    </form>
  )
}
