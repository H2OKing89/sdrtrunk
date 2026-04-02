import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { channelsApi, type ChannelDTO, type ChannelRequest } from '../api/client'

export function ChannelDetail() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [mutationError, setMutationError] = useState<string | null>(null)

  const { data: channel, isLoading, error } = useQuery({
    queryKey: ['channels', id],
    queryFn: () => {
      if (!id) throw new Error('No id')
      return channelsApi.getByUuid(id)
    },
    enabled: !!id,
    refetchInterval: 5_000,
  })

  const startMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.start(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['channels'] }) },
    onError: (e) => setMutationError(e instanceof Error ? e.message : 'Start failed'),
  })

  const stopMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.stop(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['channels'] }) },
    onError: (e) => setMutationError(e instanceof Error ? e.message : 'Stop failed'),
  })

  const deleteMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.delete(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => {
      setMutationError(null)
      queryClient.invalidateQueries({ queryKey: ['channels'] })
      navigate('/channels')
    },
    onError: (e) => setMutationError(e instanceof Error ? e.message : 'Delete failed'),
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error || !channel) return <p className="text-red-400">Channel not found</p>

  const freqMhz = channel.frequencyList.length > 0
    ? (channel.frequencyList[0] / 1_000_000).toFixed(4) + ' MHz'
    : '—'
  const uuid = channel.uuid ?? ''

  return (
    <div className="space-y-6 max-w-2xl">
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
          {channel.processing ? (
            <button
              onClick={() => stopMutation.mutate(uuid)}
              disabled={stopMutation.isPending}
              className="px-3 py-1.5 bg-yellow-700 hover:bg-yellow-600 text-white text-sm rounded disabled:opacity-50"
            >
              Stop
            </button>
          ) : (
            <button
              onClick={() => startMutation.mutate(uuid)}
              disabled={startMutation.isPending}
              className="px-3 py-1.5 bg-green-700 hover:bg-green-600 text-white text-sm rounded disabled:opacity-50"
            >
              Start
            </button>
          )}
          <button
            onClick={() => {
              if (window.confirm(`Delete channel "${channel.name}"?`)) {
                deleteMutation.mutate(uuid)
              }
            }}
            disabled={deleteMutation.isPending}
            className="px-3 py-1.5 bg-red-900 hover:bg-red-800 text-white text-sm rounded disabled:opacity-50"
          >
            Delete
          </button>
        </div>
      </div>

      {mutationError && (
        <p className="text-red-400 text-sm">{mutationError}</p>
      )}

      <div className="rounded-lg border border-gray-800 bg-gray-900 divide-y divide-gray-800">
        <Row label="Status">
          {channel.processing ? (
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
        <Row label="Alias List">{channel.aliasListName ?? '—'}</Row>
        <Row label="Auto Start">{channel.autoStart ? 'Yes' : 'No'}</Row>
        {channel.auxiliaryDecoders.length > 0 && (
          <Row label="Aux Decoders">{channel.auxiliaryDecoders.join(', ')}</Row>
        )}
        {channel.recordingTypes.length > 0 && (
          <Row label="Recording">{channel.recordingTypes.join(', ')}</Row>
        )}
        {channel.eventLogTypes.length > 0 && (
          <Row label="Event Logs">{channel.eventLogTypes.join(', ')}</Row>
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

      <ChannelEditor key={channel.uuid ?? String(channel.id)} channel={channel} />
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

const DECODER_TYPES = ['AM', 'DMR', 'LTR', 'LTR_NET', 'MPT1327', 'NBFM', 'PASSPORT', 'P25_PHASE1', 'P25_PHASE2']

const AUX_DECODERS = ['DCS', 'FLEETSYNC2', 'LJ_1200', 'MDC1200', 'TAIT_1200']

const RECORDER_TYPES = [
  'AUDIO', 'BASEBAND', 'DEMODULATED_BIT_STREAM',
  'TRAFFIC_BASEBAND', 'TRAFFIC_DEMODULATED_BIT_STREAM',
  'MBE_CALL_SEQUENCE', 'TRAFFIC_MBE_CALL_SEQUENCE',
]

const EVENT_LOG_TYPES = [
  'DECODED_MESSAGE', 'TRAFFIC_DECODED_MESSAGE',
  'CALL_EVENT', 'TRAFFIC_CALL_EVENT',
]

function decoderConfigDefaults(decoderType: string): Record<string, unknown> {
  switch (decoderType) {
    case 'P25_PHASE1': return { trafficChannelPoolSize: 20, ignoreDataCalls: false, modulation: 'C4FM' }
    case 'P25_PHASE2': return { trafficChannelPoolSize: 20, ignoreDataCalls: false, autoDetectScrambleParameters: true }
    case 'DMR': return { trafficChannelPoolSize: 20, ignoreDataCalls: true, ignoreCRCChecksums: false, useCompressedTalkgroups: false }
    case 'MPT1327': return { channelMapName: '', callTimeoutSeconds: 30, trafficChannelPoolSize: 20, sync: 'NORMAL' }
    case 'LTR': return { messageDirection: 'OSW' }
    case 'LTR_NET': return { messageDirection: 'OSW' }
    case 'NBFM': return { bandwidth: 'BW_12_5', talkgroup: 1, audioFilter: true }
    case 'AM': return { bandwidth: 'BW_25_0', talkgroup: 1, squelchThreshold: -78, squelchAutoTrack: true }
    default: return {}
  }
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

function ChannelEditor({ channel }: { channel: ChannelDTO }) {
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState<ChannelRequest>({
    name: channel.name,
    system: channel.system ?? '',
    site: channel.site ?? '',
    aliasListName: channel.aliasListName ?? '',
    frequencyHz: channel.frequencyList[0] ?? 0,
    decoderType: channel.decoderType ?? undefined,
    decoderConfig: channel.decoderConfig ?? undefined,
    auxiliaryDecoders: channel.auxiliaryDecoders ?? [],
    recordingTypes: channel.recordingTypes ?? [],
    eventLogTypes: channel.eventLogTypes ?? [],
    autoStart: channel.autoStart,
  })

  useEffect(() => {
    if (!open) {
      setForm({
        name: channel.name,
        system: channel.system ?? '',
        site: channel.site ?? '',
        aliasListName: channel.aliasListName ?? '',
        frequencyHz: channel.frequencyList[0] ?? 0,
        decoderType: channel.decoderType ?? undefined,
        decoderConfig: channel.decoderConfig ?? undefined,
        auxiliaryDecoders: channel.auxiliaryDecoders ?? [],
        recordingTypes: channel.recordingTypes ?? [],
        eventLogTypes: channel.eventLogTypes ?? [],
        autoStart: channel.autoStart,
      })
    }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel])

  const updateMutation = useMutation({
    mutationFn: (req: ChannelRequest) => {
      if (!channel.uuid) throw new Error('Channel has no UUID — save not possible')
      return channelsApi.update(channel.uuid, req)
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['channels'] })
      setOpen(false)
    },
  })

  const handleDecoderTypeChange = (newType: string) => {
    setForm(f => ({
      ...f,
      decoderType: newType || undefined,
      decoderConfig: newType ? decoderConfigDefaults(newType) : undefined,
    }))
  }

  const handleConfigChange = (key: string, value: unknown) => {
    setForm(f => ({ ...f, decoderConfig: { ...(f.decoderConfig ?? {}), [key]: value } }))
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
    <div className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-4">
      <h2 className="text-white font-semibold">Edit Channel</h2>
      {updateMutation.isError && (
        <p className="text-red-400 text-sm">Save failed — check values and try again.</p>
      )}

      <div className="grid grid-cols-2 gap-3">
        <Field label="Name">
          <input
            value={form.name ?? ''}
            onChange={e => setForm(f => ({ ...f, name: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Decoder Type">
          <select
            value={form.decoderType ?? ''}
            onChange={e => handleDecoderTypeChange(e.target.value)}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          >
            <option value="">— None —</option>
            {DECODER_TYPES.map(dt => <option key={dt} value={dt}>{dt}</option>)}
          </select>
        </Field>
        <Field label="Frequency (Hz)">
          <input
            type="number"
            value={form.frequencyHz ?? 0}
            onChange={e => setForm(f => ({ ...f, frequencyHz: Number(e.target.value) }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="System">
          <input
            value={form.system ?? ''}
            onChange={e => setForm(f => ({ ...f, system: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Site">
          <input
            value={form.site ?? ''}
            onChange={e => setForm(f => ({ ...f, site: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Alias List">
          <input
            value={form.aliasListName ?? ''}
            onChange={e => setForm(f => ({ ...f, aliasListName: e.target.value }))}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          />
        </Field>
        <Field label="Auto Start">
          <input
            type="checkbox"
            checked={!!form.autoStart}
            onChange={e => setForm(f => ({ ...f, autoStart: e.target.checked }))}
            className="w-4 h-4 mt-1"
          />
        </Field>

        {form.decoderType && form.decoderConfig && (
          <DecoderConfigFields
            decoderType={form.decoderType}
            config={form.decoderConfig}
            onChange={handleConfigChange}
          />
        )}

        <CheckboxGroup
          label="Auxiliary Decoders"
          options={AUX_DECODERS}
          selected={form.auxiliaryDecoders ?? []}
          onChange={v => setForm(f => ({ ...f, auxiliaryDecoders: v }))}
        />
        <CheckboxGroup
          label="Recording Types"
          options={RECORDER_TYPES}
          selected={form.recordingTypes ?? []}
          onChange={v => setForm(f => ({ ...f, recordingTypes: v }))}
        />
        <CheckboxGroup
          label="Event Log Types"
          options={EVENT_LOG_TYPES}
          selected={form.eventLogTypes ?? []}
          onChange={v => setForm(f => ({ ...f, eventLogTypes: v }))}
        />
      </div>

      <div className="flex gap-2 pt-1">
        <button
          onClick={() => updateMutation.mutate(form)}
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
