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
    onSuccess: () => { setMutationError(null); queryClient.invalidateQueries({ queryKey: ['channels'] }) },
    onError: (e) => setMutationError(e instanceof Error ? e.message : 'Start failed'),
  })

  const stopMutation = useMutation({
    mutationFn: (uuid: string) => channelsApi.stop(uuid),
    onMutate: () => { setMutationError(null) },
    onSuccess: () => { setMutationError(null); queryClient.invalidateQueries({ queryKey: ['channels'] }) },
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

function ChannelEditor({ channel }: { channel: ChannelDTO }) {
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState<ChannelRequest>({
    name: channel.name,
    system: channel.system ?? '',
    site: channel.site ?? '',
    aliasListName: channel.aliasListName ?? '',
    frequencyHz: channel.frequencyList[0] ?? 0,
  })

  useEffect(() => {
    if (!open) {
      setForm({
        name: channel.name,
        system: channel.system ?? '',
        site: channel.site ?? '',
        aliasListName: channel.aliasListName ?? '',
        frequencyHz: channel.frequencyList[0] ?? 0,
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
    <div className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-3">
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
