import { useEffect, useId, useMemo, useRef, useState } from 'react'
import { useBlocker } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { channelMapsApi, getApiErrorMessage, type ChannelMapDTO, type ChannelMapRangeDTO, type ChannelMapRequest } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { PlaylistEditorTabs } from '../components/PlaylistEditorTabs'

interface EditableChannelMapRange extends ChannelMapRangeDTO {
  clientKey: string
}

function createChannelMapRangeKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }

  return `channel-map-range-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function toEditableRange(range: ChannelMapRangeDTO): EditableChannelMapRange {
  return { ...range, clientKey: createChannelMapRangeKey() }
}

function toRangeRequest(range: EditableChannelMapRange): ChannelMapRangeDTO {
  return {
    first: range.first,
    last: range.last,
    baseFrequencyHz: range.baseFrequencyHz,
    stepSizeHz: range.stepSizeHz,
  }
}

function normalizeRangeValue(field: keyof ChannelMapRangeDTO, value: number) {
  if (!Number.isFinite(value)) {
    return field === 'stepSizeHz' ? 1 : 0
  }

  return Math.trunc(value)
}

function validateRanges(ranges: EditableChannelMapRange[]): string[] {
  const errors: string[] = []

  ranges.forEach((range, index) => {
    const prefix = `Range ${index + 1}`

    if (!Number.isFinite(range.first)) {
      errors.push(`${prefix}: first must be a finite number.`)
    } else if (range.first < 0) {
      errors.push(`${prefix}: first must be 0 or greater.`)
    }

    if (!Number.isFinite(range.last)) {
      errors.push(`${prefix}: last must be a finite number.`)
    }

    if (Number.isFinite(range.first) && Number.isFinite(range.last) && range.last <= range.first) {
      errors.push(`${prefix}: last must be greater than first.`)
    }

    if (!Number.isFinite(range.baseFrequencyHz)) {
      errors.push(`${prefix}: base frequency must be a finite number.`)
    } else if (range.baseFrequencyHz < 0) {
      errors.push(`${prefix}: base frequency must be 0 or greater.`)
    }

    if (!Number.isFinite(range.stepSizeHz)) {
      errors.push(`${prefix}: step size must be a finite number.`)
    } else if (range.stepSizeHz < 1) {
      errors.push(`${prefix}: step size must be at least 1 Hz.`)
    }
  })

  const orderedRanges = ranges
    .map((range, index) => ({ index, range }))
    .filter(({ range }) => Number.isFinite(range.first) && Number.isFinite(range.last))
    .sort((left, right) => left.range.first - right.range.first)

  for (let index = 1; index < orderedRanges.length; index += 1) {
    const previous = orderedRanges[index - 1]
    const current = orderedRanges[index]

    if (current.range.first <= previous.range.last) {
      errors.push(`Range ${previous.index + 1} and Range ${current.index + 1}: ranges overlap.`)
    }
  }

  return errors
}

export function ChannelMaps() {
  const queryClient = useQueryClient()
  const [showCreate, setShowCreate] = useState(false)
  const [editing, setEditing] = useState<ChannelMapDTO | null>(null)
  const [mutationError, setMutationError] = useState<string | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<{
    id: string
    name: string
    trigger: HTMLButtonElement | null
  } | null>(null)

  const { data: maps = [], isLoading, error } = useQuery({
    queryKey: ['channel-maps'],
    queryFn: channelMapsApi.getAll,
    refetchInterval: 30_000,
  })

  const createMutation = useMutation({
    mutationFn: (req: ChannelMapRequest) => channelMapsApi.create(req),
    onMutate: () => setMutationError(null),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['channel-maps'] })
      setShowCreate(false)
    },
    onError: (error: unknown) => {
      setMutationError(getApiErrorMessage(error, 'Save failed — check values and try again.'))
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, req }: { id: string; req: ChannelMapRequest }) =>
      channelMapsApi.update(id, req),
    onMutate: () => setMutationError(null),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['channel-maps'] })
      setEditing(null)
    },
    onError: (error: unknown) => {
      setMutationError(getApiErrorMessage(error, 'Save failed — check values and try again.'))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => channelMapsApi.delete(id),
    onMutate: () => setMutationError(null),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['channel-maps'] })
      setDeleteConfirm(null)
    },
    onError: (error: unknown) => {
      setMutationError(getApiErrorMessage(error, 'Delete failed.'))
    },
  })

  function closeDeleteModal() {
    deleteMutation.reset()
    setDeleteConfirm(null)
  }

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load channel maps</p>

  return (
    <>
      <PlaylistEditorTabs />
      <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Channel Maps</h1>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">{maps.length} maps</span>
          <button
            onClick={() => { setShowCreate(v => !v); setEditing(null) }}
            className="px-3 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
          >
            {showCreate ? 'Cancel' : '+ New Map'}
          </button>
        </div>
      </div>

      {!showCreate && mutationError && <p className="text-red-400 text-sm">{mutationError}</p>}

      {showCreate && (
        <ChannelMapForm
          onSave={req => createMutation.mutateAsync(req).then(() => undefined)}
          isPending={createMutation.isPending}
          saveError={mutationError}
          onCancel={() => setShowCreate(false)}
        />
      )}

      {editing && (
        <ChannelMapForm
          initial={editing}
          onSave={req => {
            const id = editing.id
            return updateMutation.mutateAsync({ id, req }).then(() => undefined)
          }}
          isPending={updateMutation.isPending}
          saveError={mutationError}
          onCancel={() => setEditing(null)}
        />
      )}

      {maps.length === 0 ? (
        <p className="text-gray-500 text-sm">No channel maps configured.</p>
      ) : (
        <div className="space-y-3">
          {maps.map(m => (
            <ChannelMapCard
              key={m.id}
              map={m}
              onEdit={() => { setEditing(m); setShowCreate(false) }}
              onDelete={(trigger) => setDeleteConfirm({ id: m.id, name: m.name, trigger })}
            />
          ))}
        </div>
      )}

      {deleteConfirm && (
        <ConfirmationModal
          title="Delete channel map?"
          description={deleteConfirm.name}
          confirmBusy={deleteMutation.isPending}
          errorMessage={deleteMutation.isError ? 'Delete failed.' : null}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={() => deleteMutation.mutate(deleteConfirm.id)}
          onCancel={closeDeleteModal}
        />
      )}
      </div>
    </>
  )
}

function ChannelMapCard({
  map,
  onEdit,
  onDelete,
}: {
  map: ChannelMapDTO
  onEdit: () => void
  onDelete: (trigger: HTMLButtonElement | null) => void
}) {
  return (
    <div className="rounded-lg border border-gray-800 bg-gray-900 p-4">
      <div className="flex items-center justify-between mb-2">
        <h2 className="font-medium text-white">{map.name}</h2>
        <div className="flex gap-2">
          <button
            onClick={onEdit}
            className="px-3 py-1 bg-gray-700 hover:bg-gray-600 text-white text-xs rounded"
          >
            Edit
          </button>
          <button
            onClick={(event) => onDelete(event.currentTarget)}
            className="px-3 py-1 bg-red-900 hover:bg-red-800 text-white text-xs rounded"
          >
            Delete
          </button>
        </div>
      </div>
      {(map.ranges?.length ?? 0) > 0 ? (
        <table className="w-full text-xs text-gray-400">
          <thead>
            <tr className="text-gray-500 uppercase">
              <th className="text-left pb-1">First</th>
              <th className="text-left pb-1">Last</th>
              <th className="text-left pb-1">Base (MHz)</th>
              <th className="text-left pb-1">Step (Hz)</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-800">
            {(map.ranges ?? []).map((r, index) => (
              <tr key={`${map.id}:${index}`}>
                <td className="py-1">{r.first}</td>
                <td className="py-1">{r.last}</td>
                <td className="py-1">
                  {typeof r.baseFrequencyHz === 'number' && Number.isFinite(r.baseFrequencyHz)
                    ? (r.baseFrequencyHz / 1_000_000).toFixed(4)
                    : '—'}
                </td>
                <td className="py-1">{r.stepSizeHz}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <p className="text-xs text-gray-600">No ranges defined</p>
      )}
    </div>
  )
}

function ChannelMapForm({
  initial,
  onSave,
  isPending,
  saveError,
  onCancel,
}: {
  initial?: ChannelMapDTO
  onSave: (req: ChannelMapRequest) => Promise<void>
  isPending: boolean
  saveError: string | null
  onCancel: () => void
}) {
  const [name, setName] = useState(initial?.name ?? '')
  const [ranges, setRanges] = useState<EditableChannelMapRange[]>(() =>
    (initial?.ranges ?? []).map(toEditableRange)
  )
  const nameInputId = useId()
  const [rangeError, setRangeError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [nameError, setNameError] = useState<string | null>(null)
  const [baselineName, setBaselineName] = useState(initial?.name ?? '')
  const [baselineRangesJson, setBaselineRangesJson] = useState(() => JSON.stringify(initial?.ranges ?? []))
  const [navigationConfirmOpen, setNavigationConfirmOpen] = useState(false)
  const isDirtyRef = useRef(false)
  const isMountedRef = useRef(true)

  useEffect(() => {
    isMountedRef.current = true

    return () => {
      isMountedRef.current = false
    }
  }, [])

  const requestedRanges = useMemo(
    () => ranges.map(toRangeRequest),
    [ranges],
  )
  const requestedRangesJson = useMemo(
    () => JSON.stringify(requestedRanges),
    [requestedRanges],
  )
  const isDirty = name !== baselineName || requestedRangesJson !== baselineRangesJson
  const rangeValidation = useMemo(() => validateRanges(ranges), [ranges])
  const blocker = useBlocker(() => isDirtyRef.current)

  useEffect(() => {
    isDirtyRef.current = isDirty
  }, [isDirty])

  useEffect(() => {
    const nextName = initial?.name ?? ''
    const nextRanges = (initial?.ranges ?? []).map(toEditableRange)
    setName(nextName)
    setRanges(nextRanges)
    setBaselineName(nextName)
    setBaselineRangesJson(JSON.stringify(initial?.ranges ?? []))
    setRangeError(null)
    setFieldErrors({})
    setNameError(null)
    setNavigationConfirmOpen(false)
  }, [initial])

  useEffect(() => {
    if (!isDirty) {
      return
    }

    const handleBeforeUnload = (event: BeforeUnloadEvent) => {
      event.preventDefault()
      event.returnValue = ''
    }

    window.addEventListener('beforeunload', handleBeforeUnload)
    return () => {
      window.removeEventListener('beforeunload', handleBeforeUnload)
    }
  }, [isDirty])

  useEffect(() => {
    if (blocker.state === 'blocked') {
      setNavigationConfirmOpen(true)
      return
    }

    setNavigationConfirmOpen(false)
  }, [blocker.state])

  const addRange = () =>
    setRanges(rs => [
      ...rs,
      { clientKey: createChannelMapRangeKey(), first: 1, last: 100, baseFrequencyHz: 450_000_000, stepSizeHz: 12_500 },
    ])

  const fieldKey = (clientKey: string, field: keyof ChannelMapRangeDTO) => `${clientKey}:${field}`

  const fieldLabel = (field: keyof ChannelMapRangeDTO) => {
    switch (field) {
      case 'first':
        return 'First'
      case 'last':
        return 'Last'
      case 'baseFrequencyHz':
        return 'Base (Hz)'
      case 'stepSizeHz':
        return 'Step (Hz)'
    }
  }

  const updateRange = (clientKey: string, field: keyof ChannelMapRangeDTO, rawValue: string) => {
    const trimmed = rawValue.trim()
    const minimum = field === 'stepSizeHz' ? 1 : 0
    const key = fieldKey(clientKey, field)
    const label = fieldLabel(field)

    if (!trimmed) {
      setFieldErrors((prev) => ({ ...prev, [key]: `${label} is required.` }))
      return
    }

    const parsed = Number(trimmed)
    if (!Number.isFinite(parsed)) {
      setFieldErrors((prev) => ({ ...prev, [key]: `${label} must be a finite number.` }))
      return
    }

    if (parsed < minimum) {
      const minimumText = minimum === 0 ? '0 or greater' : `${minimum} or greater`
      setFieldErrors((prev) => ({ ...prev, [key]: `${label} must be ${minimumText}.` }))
      return
    }

    setFieldErrors((prev) => {
      if (!(key in prev)) {
        return prev
      }
      const next = { ...prev }
      delete next[key]
      return next
    })

    const normalized = normalizeRangeValue(field, parsed)
    setRanges(rs => rs.map((r) => (r.clientKey === clientKey ? { ...r, [field]: normalized } : r)))
  }

  const removeRange = (clientKey: string) => {
    setRanges(rs => rs.filter((r) => r.clientKey !== clientKey))
    setFieldErrors((prev) => {
      const next = { ...prev }
      delete next[fieldKey(clientKey, 'first')]
      delete next[fieldKey(clientKey, 'last')]
      delete next[fieldKey(clientKey, 'baseFrequencyHz')]
      delete next[fieldKey(clientKey, 'stepSizeHz')]
      return next
    })
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    const trimmedName = name.trim()
    if (!trimmedName) {
      setNameError('Name is required')
      return
    }
    setNameError(null)

    if (Object.keys(fieldErrors).length > 0) {
      setRangeError('Fix the highlighted range field errors before saving.')
      return
    }

    const rangeErrors = validateRanges(ranges)
    if (rangeErrors.length > 0) {
      setRangeError(rangeErrors.join(' '))
      return
    }

    setRangeError(null)
    try {
      await onSave({ name: trimmedName, ranges: requestedRanges })
      if (isMountedRef.current) {
        setBaselineName(trimmedName)
        setBaselineRangesJson(requestedRangesJson)
      }
    } catch {
      // Save errors are surfaced by saveError from the parent mutation handler.
    }
  }

  function confirmBlockedNavigation() {
    if (blocker.state === 'blocked') {
      blocker.proceed()
    }
    setNavigationConfirmOpen(false)
  }

  function cancelBlockedNavigation() {
    if (blocker.state === 'blocked') {
      blocker.reset()
    }
    setNavigationConfirmOpen(false)
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-4"
    >
      <h2 className="text-white font-semibold text-sm">
        {initial ? 'Edit Channel Map' : 'New Channel Map'}
      </h2>
      {saveError && <p className="text-red-400 text-sm">{saveError}</p>}
      {rangeError && <p className="text-red-400 text-sm">{rangeError}</p>}
      <div>
        <label htmlFor={nameInputId} className="block text-xs text-gray-400 mb-1">Name *</label>
        <input
          id={nameInputId}
          required
          value={name}
          onChange={e => { setName(e.target.value); setNameError(null) }}
          className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
        />
        {nameError && <p className="text-red-400 text-xs mt-1">{nameError}</p>}
      </div>

      <div>
        <div className="flex items-center justify-between mb-2">
          <span className="text-xs text-gray-400">Ranges</span>
          <button
            type="button"
            onClick={addRange}
            className="text-xs text-blue-400 hover:text-blue-300"
          >
            + Add Range
          </button>
        </div>
        {ranges.map((r) => (
          <div key={r.clientKey} className="grid grid-cols-5 gap-2 mb-2 items-center">
            <RangeField
              id={`${r.clientKey}-first`}
              label="First"
              value={r.first}
              min={0}
              error={fieldErrors[fieldKey(r.clientKey, 'first')] ?? null}
              onChange={v => updateRange(r.clientKey, 'first', v)}
            />
            <RangeField
              id={`${r.clientKey}-last`}
              label="Last"
              value={r.last}
              min={1}
              error={fieldErrors[fieldKey(r.clientKey, 'last')] ?? null}
              onChange={v => updateRange(r.clientKey, 'last', v)}
            />
            <RangeField
              id={`${r.clientKey}-base`}
              label="Base (Hz)"
              value={r.baseFrequencyHz}
              min={0}
              error={fieldErrors[fieldKey(r.clientKey, 'baseFrequencyHz')] ?? null}
              onChange={v => updateRange(r.clientKey, 'baseFrequencyHz', v)}
            />
            <RangeField
              id={`${r.clientKey}-step`}
              label="Step (Hz)"
              value={r.stepSizeHz}
              min={1}
              error={fieldErrors[fieldKey(r.clientKey, 'stepSizeHz')] ?? null}
              onChange={v => updateRange(r.clientKey, 'stepSizeHz', v)}
            />
            <button
              type="button"
              onClick={() => removeRange(r.clientKey)}
              className="self-end pb-0.5 text-xs text-red-400 hover:text-red-300"
            >
              ✕
            </button>
          </div>
        ))}
        {ranges.length === 0 && (
          <p className="text-xs text-gray-600">No ranges — click "+ Add Range" to add one.</p>
        )}
      </div>

      <div className="flex gap-2">
        <button
          type="submit"
          disabled={isPending || Object.keys(fieldErrors).length > 0 || rangeValidation.length > 0 || name.trim() === ''}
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

      {navigationConfirmOpen && (
        <ConfirmationModal
          title="Discard unsaved changes?"
          description="You have unsaved channel map edits. Leave this page and lose those changes?"
          confirmLabel="Discard"
          cancelLabel="Stay"
          onConfirm={confirmBlockedNavigation}
          onCancel={cancelBlockedNavigation}
        />
      )}
    </form>
  )
}

function RangeField({
  id,
  label,
  value,
  min,
  error,
  onChange,
}: {
  id: string
  label: string
  value: number
  min: number
  error: string | null
  onChange: (v: string) => void
}) {
  return (
    <div>
      <label htmlFor={id} className="block text-xs text-gray-500 mb-1">{label}</label>
      <input
        id={id}
        type="number"
        min={min}
        value={value}
        onChange={e => onChange(e.target.value)}
        aria-invalid={error ? 'true' : undefined}
        className={`w-full rounded px-2 py-1 text-white text-xs ${error
          ? 'bg-gray-800 border border-red-500'
          : 'bg-gray-800 border border-gray-700'
        }`}
      />
      {error && <p className="mt-1 text-xs text-red-400">{error}</p>}
    </div>
  )
}
