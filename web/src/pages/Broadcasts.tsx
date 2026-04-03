import { Fragment, useEffect, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { aliasesApi, broadcastsApi, getApiErrorMessage, type BroadcastConfigDTO, type BroadcastRequest } from '../api/client'

function haveSameStringMembers(left: string[], right: string[]) {
  if (left.length !== right.length) {
    return false
  }

  const sortedLeft = [...left].sort()
  const sortedRight = [...right].sort()

  for (let index = 0; index < sortedLeft.length; index += 1) {
    if (sortedLeft[index] !== sortedRight[index]) {
      return false
    }
  }

  return true
}

export function Broadcasts() {
  const queryClient = useQueryClient()
  const [showCreate, setShowCreate] = useState(false)
  const [editing, setEditing] = useState<BroadcastConfigDTO | null>(null)
  const [expandedId, setExpandedId] = useState<string | null>(null)
  const [deleteError, setDeleteError] = useState<string | null>(null)

  const { data: configs = [], isLoading, error } = useQuery({
    queryKey: ['broadcasts'],
    queryFn: broadcastsApi.getAll,
    refetchInterval: 30_000,
  })

  const createMutation = useMutation({
    mutationFn: (req: BroadcastRequest) => broadcastsApi.create(req),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['broadcasts'] })
      setShowCreate(false)
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, req }: { id: string; req: Partial<BroadcastRequest> }) =>
      broadcastsApi.update(id, req),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['broadcasts'] })
      setEditing(null)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => broadcastsApi.delete(id),
    onMutate: () => setDeleteError(null),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['broadcasts'] }),
    onError: (err: unknown) => setDeleteError(getApiErrorMessage(err, 'Delete failed.')),
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load broadcast configurations</p>

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Broadcast Configurations</h1>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">{configs.length} configs</span>
          <button
            onClick={() => { setShowCreate(v => !v); setEditing(null) }}
            className="px-3 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
          >
            {showCreate ? 'Cancel' : '+ New Config'}
          </button>
        </div>
      </div>

      {showCreate && (
        <BroadcastForm
          onSave={req => { createMutation.mutate(req) }}
          isPending={createMutation.isPending}
          saveError={createMutation.isError}
          onCancel={() => setShowCreate(false)}
        />
      )}

      {editing && (
        <BroadcastForm
          initial={editing}
          onSave={req => updateMutation.mutate({ id: editing.id, req })}
          isPending={updateMutation.isPending}
          saveError={updateMutation.isError}
          onCancel={() => setEditing(null)}
        />
      )}

      {deleteError && <p className="text-red-400 text-sm">{deleteError}</p>}

      {configs.length === 0 ? (
        <p className="text-gray-500 text-sm">No broadcast configurations defined.</p>
      ) : (
        <table className="w-full text-sm">
          <thead>
            <tr className="text-xs text-gray-500 uppercase border-b border-gray-800">
              <th className="text-left pb-2 pr-4">Name</th>
              <th className="text-left pb-2 pr-4">Type</th>
              <th className="text-left pb-2 pr-4">Host</th>
              <th className="text-left pb-2 pr-4">Port</th>
              <th className="text-left pb-2 pr-4">Enabled</th>
              <th className="text-left pb-2 pr-4">Alias Lists</th>
              <th className="pb-2" />
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-800">
            {configs.map(c => (
              <Fragment key={c.id}>
                <tr className="text-gray-300">
                  <td className="py-2 pr-4">{c.name}</td>
                  <td className="py-2 pr-4">
                    <span className="text-xs bg-gray-800 rounded px-1.5 py-0.5 text-blue-300">
                      {c.type}
                    </span>
                  </td>
                  <td className="py-2 pr-4 font-mono text-xs">{c.host || '—'}</td>
                  <td className="py-2 pr-4 font-mono text-xs">{c.port || '—'}</td>
                  <td className="py-2 pr-4">
                    <span
                      className={`text-xs font-medium ${c.enabled ? 'text-green-400' : 'text-gray-600'}`}
                    >
                      {c.enabled ? 'Yes' : 'No'}
                    </span>
                  </td>
                  <td className="py-2 pr-4">
                    <button
                      onClick={() => setExpandedId(expandedId === c.id ? null : c.id)}
                      className="text-xs text-blue-400 hover:text-blue-300"
                    >
                      {expandedId === c.id ? 'Close' : 'Manage'}
                    </button>
                  </td>
                  <td className="py-2">
                    <div className="flex justify-end gap-2">
                      <button
                        onClick={() => { setEditing(c); setShowCreate(false) }}
                        className="px-2 py-1 bg-gray-700 hover:bg-gray-600 text-white text-xs rounded"
                      >
                        Edit
                      </button>
                      <button
                        onClick={() => {
                          if (window.confirm(`Delete broadcast config "${c.name}"?`)) {
                            deleteMutation.mutate(c.id)
                          }
                        }}
                        className="px-2 py-1 bg-red-900 hover:bg-red-800 text-white text-xs rounded"
                      >
                        Delete
                      </button>
                    </div>
                  </td>
                </tr>
                {expandedId === c.id && (
                  <tr>
                    <td colSpan={7} className="pb-3 px-2">
                      <div className="bg-gray-800 rounded p-3 border border-gray-700">
                        <h3 className="text-xs font-medium text-gray-400 mb-2">Assign Alias Lists</h3>
                        <AliasListPicker configId={c.id} onDone={() => setExpandedId(null)} />
                      </div>
                    </td>
                  </tr>
                )}
              </Fragment>
            ))}
          </tbody>
        </table>
      )}
    </div>
  )
}

/** Type guard that narrows a partial form value to a full BroadcastRequest. */
function isBroadcastRequest(req: Partial<BroadcastRequest>): req is BroadcastRequest {
  return (
    typeof req.name === 'string' && req.name.trim() !== '' &&
    typeof req.type === 'string' && req.type.trim() !== '' &&
    typeof req.host === 'string' && req.host.trim() !== '' &&
    typeof req.port === 'number' && req.port > 0 &&
    typeof req.enabled === 'boolean'
  )
}

function BroadcastForm({
  initial,
  onSave,
  isPending,
  saveError,
  onCancel,
}: {
  initial?: BroadcastConfigDTO
  onSave: (req: BroadcastRequest) => void
  isPending: boolean
  saveError: boolean
  onCancel: () => void
}) {
  const { data: types = [] } = useQuery({
    queryKey: ['broadcast-types'],
    queryFn: broadcastsApi.getTypes,
    staleTime: Infinity,
  })

  const [form, setForm] = useState<Partial<BroadcastRequest>>({
    name: initial?.name ?? '',
    type: initial?.type ?? '',
    host: initial?.host ?? '',
    port: initial?.port ?? undefined,
    enabled: initial?.enabled ?? true,
  })
  const [validationError, setValidationError] = useState<string | null>(null)

  const set = <K extends keyof BroadcastRequest>(field: K, value: BroadcastRequest[K]) =>
    setForm(f => ({ ...f, [field]: value }))

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    const missing: string[] = []
    if (!form.name?.trim()) missing.push('Name')
    if (!initial && !form.type?.trim()) missing.push('Type')
    if (!form.host?.trim()) missing.push('Host')
    if (!(Number.isInteger(form.port) && (form.port as number) > 0)) missing.push('Port')
    if (missing.length > 0) {
      setValidationError(`Required fields missing: ${missing.join(', ')}`)
      return
    }
    setValidationError(null)
    if (!isBroadcastRequest(form)) {
      setValidationError('Internal error: required fields are incomplete. Please check all required fields.')
      return
    }
    onSave(form)
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-3"
    >
      <h2 className="text-white font-semibold text-sm">
        {initial ? 'Edit Broadcast Config' : 'New Broadcast Config'}
      </h2>
      {saveError && <p className="text-red-400 text-sm">Save failed — check values and try again.</p>}
      {validationError && <p className="text-red-400 text-sm">{validationError}</p>}

      <Field label="Name *">
        <input
          required
          value={form.name ?? ''}
          onChange={e => set('name', e.target.value)}
          className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
        />
      </Field>

      {!initial ? (
        <Field label="Type *">
          <select
            required
            value={form.type ?? ''}
            onChange={e => set('type', e.target.value)}
            className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
          >
            <option value="">— select —</option>
            {types.map(t => (
              <option key={t} value={t}>{t}</option>
            ))}
          </select>
        </Field>
      ) : (
        <Field label="Type">
          <span className="text-sm text-gray-400">{initial.type}</span>
        </Field>
      )}

      <Field label="Host *">
        <input
          value={form.host ?? ''}
          onChange={e => set('host', e.target.value)}
          className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
        />
      </Field>

      <Field label="Port *">
        <input
          type="number"
          min={1}
          max={65535}
          value={form.port ?? ''}
          onChange={e => {
            const n = parseInt(e.target.value, 10)
            if (Number.isFinite(n)) {
              set('port', Math.min(65535, Math.max(1, n)))
            } else {
              setForm(f => ({ ...f, port: undefined }))
            }
          }}
          className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
        />
      </Field>

      <Field label="Enabled">
        <input
          type="checkbox"
          checked={form.enabled ?? true}
          onChange={e => set('enabled', e.target.checked)}
          className="rounded"
        />
      </Field>

      <div className="flex gap-2 pt-1">
        <button
          type="submit"
          disabled={isPending}
          className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50"
        >
          {isPending ? 'Saving…' : 'Save'}
        </button>
        <button
          type="button"
          onClick={onCancel}
          className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
        >
          Cancel
        </button>
      </div>
    </form>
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

function AliasListPicker({ configId, onDone }: { configId: string; onDone: () => void }) {
  const queryClient = useQueryClient()

  const { data: available = [] } = useQuery({
    queryKey: ['alias-lists'],
    queryFn: aliasesApi.getLists,
    staleTime: Infinity,
  })

  const { data: assigned = [], isLoading } = useQuery({
    queryKey: ['broadcast-alias-lists', configId],
    queryFn: () => broadcastsApi.getAliasLists(configId),
  })

  const [checked, setChecked] = useState<string[]>([])

  useEffect(() => {
    setChecked(prev => (haveSameStringMembers(prev, assigned) ? prev : assigned))
  }, [assigned])

  const saveMutation = useMutation({
    mutationFn: (names: string[]) => broadcastsApi.setAliasLists(configId, names),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['broadcast-alias-lists', configId] })
      onDone()
    },
  })

  const toggle = (name: string) =>
    setChecked(prev => prev.includes(name) ? prev.filter(n => n !== name) : [...prev, name])

  if (isLoading) return <p className="text-gray-400 text-xs">Loading…</p>

  if (available.length === 0) {
    return <p className="text-gray-500 text-xs italic">No alias lists defined.</p>
  }

  return (
    <div className="space-y-2">
      <div className="grid grid-cols-2 sm:grid-cols-3 gap-1">
        {available.map(name => (
          <label key={name} className="flex items-center gap-1.5 text-xs text-gray-300 cursor-pointer">
            <input
              type="checkbox"
              checked={checked.includes(name)}
              onChange={() => toggle(name)}
              className="rounded"
            />
            <span className="truncate">{name}</span>
          </label>
        ))}
      </div>
      {saveMutation.isError && (
        <p className="text-red-400 text-xs">Save failed.</p>
      )}
      <div className="flex gap-2 pt-1">
        <button
          onClick={() => saveMutation.mutate(checked)}
          disabled={saveMutation.isPending}
          className="px-3 py-1 bg-blue-700 hover:bg-blue-600 text-white text-xs rounded disabled:opacity-50"
        >
          {saveMutation.isPending ? 'Saving…' : 'Save'}
        </button>
        <button
          onClick={onDone}
          className="px-3 py-1 bg-gray-700 hover:bg-gray-600 text-white text-xs rounded"
        >
          Cancel
        </button>
      </div>
    </div>
  )
}
