import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { getApiErrorMessage, playlistsApi, type PlaylistFileDTO } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'

export function PlaylistManager() {
  const queryClient = useQueryClient()
  const [newName, setNewName] = useState('')
  const [showCreate, setShowCreate] = useState(false)
  const [cloneTarget, setCloneTarget] = useState<PlaylistFileDTO | null>(null)
  const [cloneName, setCloneName] = useState('')
  const [createError, setCreateError] = useState<string | null>(null)
  const [cloneError, setCloneError] = useState<string | null>(null)
  const [switchError, setSwitchError] = useState<string | null>(null)
  const [deleteError, setDeleteError] = useState<string | null>(null)
  const [pendingSwitchName, setPendingSwitchName] = useState<string | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<{
    name: string
    trigger: HTMLButtonElement | null
  } | null>(null)

  const { data: playlists = [], isLoading, error } = useQuery({
    queryKey: ['playlists'],
    queryFn: playlistsApi.getAll,
  })

  const switchMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.switchActive(name),
    onMutate: (name: string) => {
      setSwitchError(null)
      setPendingSwitchName(name)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['playlists'] }),
    onError: (err: unknown) => {
      setSwitchError(getApiErrorMessage(err, 'Failed to switch playlist.'))
    },
    onSettled: () => setPendingSwitchName(null),
  })

  const createMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.create(name),
    onMutate: () => setCreateError(null),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setNewName('')
      setShowCreate(false)
      setCreateError(null)
    },
    onError: (err: unknown) => setCreateError(getApiErrorMessage(err, 'Create failed.')),
  })

  const cloneMutation = useMutation({
    mutationFn: ({ name, sourceName }: { name: string; sourceName?: string }) =>
      playlistsApi.clone(name, sourceName),
    onMutate: () => setCloneError(null),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setCloneTarget(null)
      setCloneName('')
      setCloneError(null)
    },
    onError: (err: unknown) => setCloneError(getApiErrorMessage(err, 'Clone failed.')),
  })

  const deleteMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.delete(name),
    onMutate: () => setDeleteError(null),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setDeleteConfirm(null)
    },
    onError: (err: unknown) => {
      setDeleteError(getApiErrorMessage(err, 'Failed to delete playlist.'))
    },
  })

  const pendingDeleteName = deleteMutation.isPending ? deleteMutation.variables : null

  function closeDeleteModal() {
    deleteMutation.reset()
    setDeleteError(null)
    setDeleteConfirm(null)
  }

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load playlists.</p>

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Playlist Manager</h1>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">{playlists.length} playlists</span>
          <button
            onClick={() => { setShowCreate(v => !v); setCreateError(null) }}
            className="px-3 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
          >
            {showCreate ? 'Cancel' : '+ New Playlist'}
          </button>
        </div>
      </div>

      {showCreate && (
        <div className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-3">
          <h2 className="text-white font-semibold text-sm">New Playlist</h2>
          {createError && <p className="text-red-400 text-sm">{createError}</p>}
          <div>
            <label className="block text-xs text-gray-400 mb-1">Name *</label>
            <input
              value={newName}
              onChange={e => setNewName(e.target.value)}
              placeholder="My Playlist"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
          </div>
          <div className="flex gap-2">
            <button
              onClick={() => {
                const trimmed = newName.trim()
                if (!trimmed) { setCreateError('Name is required.'); return }
                createMutation.mutate(trimmed)
              }}
              disabled={createMutation.isPending}
              className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50"
            >
              {createMutation.isPending ? 'Creating…' : 'Create'}
            </button>
            <button
              onClick={() => { setShowCreate(false); setNewName(''); setCreateError(null) }}
              className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {cloneTarget && (
        <div className="rounded-lg border border-yellow-700 bg-gray-900 p-4 space-y-3">
          <h2 className="text-white font-semibold text-sm">Clone "{cloneTarget.name}"</h2>
          {cloneError && <p className="text-red-400 text-sm">{cloneError}</p>}
          <div>
            <label className="block text-xs text-gray-400 mb-1">New Name *</label>
            <input
              value={cloneName}
              onChange={e => setCloneName(e.target.value)}
              placeholder="Copy of My Playlist"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
          </div>
          <div className="flex gap-2">
            <button
              onClick={() => {
                const trimmed = cloneName.trim()
                if (!trimmed) { setCloneError('Name is required.'); return }
                cloneMutation.mutate({ name: trimmed, sourceName: cloneTarget.name })
              }}
              disabled={cloneMutation.isPending}
              className="px-4 py-1.5 bg-yellow-700 hover:bg-yellow-600 text-white text-sm rounded disabled:opacity-50"
            >
              {cloneMutation.isPending ? 'Cloning…' : 'Clone'}
            </button>
            <button
              onClick={() => { setCloneTarget(null); setCloneName(''); setCloneError(null) }}
              className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {switchError && <p className="text-red-400 text-sm">{switchError}</p>}
      {deleteError && <p className="text-red-400 text-sm">{deleteError}</p>}

      {playlists.length === 0 ? (
        <p className="text-gray-500 text-sm">No playlists found.</p>
      ) : (
        <table className="w-full text-sm">
          <thead>
            <tr className="text-xs text-gray-500 uppercase border-b border-gray-800">
              <th className="text-left pb-2 pr-4">Name</th>
              <th className="text-left pb-2 pr-4">Path</th>
              <th className="text-left pb-2 pr-4">Status</th>
              <th className="pb-2" />
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-800">
            {playlists.map(p => (
              <tr key={p.path} className="text-gray-300">
                <td className="py-2 pr-4 font-medium">{p.name}</td>
                <td className="py-2 pr-4 font-mono text-xs text-gray-500 max-w-xs truncate">{p.path}</td>
                <td className="py-2 pr-4">
                  {p.active ? (
                    <span className="text-xs font-semibold text-green-400 bg-green-900/40 rounded px-1.5 py-0.5">
                      Active
                    </span>
                  ) : (
                    <span className="text-xs text-gray-600">Inactive</span>
                  )}
                </td>
                <td className="py-2">
                  <div className="flex justify-end gap-2">
                    <button
                      onClick={() => switchMutation.mutate(p.name)}
                      disabled={p.active || switchMutation.isPending}
                      className="px-2 py-1 bg-green-900 hover:bg-green-800 text-white text-xs rounded disabled:opacity-40"
                    >
                      {switchMutation.isPending && pendingSwitchName === p.name ? 'Switching…' : 'Switch to'}
                    </button>
                    <button
                      onClick={() => { setCloneTarget(p); setCloneName(''); setCloneError(null) }}
                      className="px-2 py-1 bg-gray-700 hover:bg-gray-600 text-white text-xs rounded"
                    >
                      Clone
                    </button>
                    <button
                      onClick={(event) => setDeleteConfirm({ name: p.name, trigger: event.currentTarget })}
                      disabled={p.active || pendingDeleteName === p.name || pendingSwitchName === p.name}
                      className="px-2 py-1 bg-red-900 hover:bg-red-800 text-white text-xs rounded disabled:opacity-40"
                    >
                      {pendingDeleteName === p.name ? 'Deleting…' : 'Delete'}
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {deleteConfirm && (
        <ConfirmationModal
          title="Delete playlist?"
          description={deleteConfirm.name}
          confirmBusy={deleteMutation.isPending}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={() => deleteMutation.mutate(deleteConfirm.name)}
          onCancel={closeDeleteModal}
        />
      )}
    </div>
  )
}
