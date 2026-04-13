import { useEffect, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { getApiErrorMessage, playlistsApi, systemApi, type PlaylistFileDTO } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { PlaylistEditorTabs } from '../components/PlaylistEditorTabs'

type PlaylistErrorKey = 'create' | 'clone' | 'register' | 'query' | 'save' | 'reload'

export function PlaylistManager() {
  const queryClient = useQueryClient()
  const [newName, setNewName] = useState('')
  const [showCreate, setShowCreate] = useState(false)
  const [registerPath, setRegisterPath] = useState('')
  const [showRegister, setShowRegister] = useState(false)
  const [cloneTarget, setCloneTarget] = useState<PlaylistFileDTO | null>(null)
  const [cloneName, setCloneName] = useState('')
  const [reloadConfirmTrigger, setReloadConfirmTrigger] = useState<HTMLButtonElement | null>(null)
  const [errors, setErrors] = useState<Record<PlaylistErrorKey, string | null>>({
    create: null,
    clone: null,
    register: null,
    query: null,
    save: null,
    reload: null,
  })
  const [switchErrors, setSwitchErrors] = useState<Record<string, string>>({})
  const [removeErrors, setRemoveErrors] = useState<Record<string, string>>({})
  const [deleteErrors, setDeleteErrors] = useState<Record<string, string>>({})
  const [pendingSwitchName, setPendingSwitchName] = useState<string | null>(null)
  const [removeConfirm, setRemoveConfirm] = useState<{
    name: string
    trigger: HTMLButtonElement | null
  } | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<{
    name: string
    trigger: HTMLButtonElement | null
  } | null>(null)

  const { data: playlists = [], isLoading, error } = useQuery({
    queryKey: ['playlists'],
    queryFn: playlistsApi.getAll,
  })

  useEffect(() => {
    setErrors((current) => ({
      ...current,
      query: error ? getApiErrorMessage(error, 'Failed to load playlists.') : null,
    }))
  }, [error])

  const switchMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.switchActive(name),
    onMutate: (name: string) => {
      setSwitchErrors(current => { const next = { ...current }; delete next[name]; return next })
      setPendingSwitchName(name)
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
    },
    onError: (err: unknown, name: string) => {
      setSwitchErrors(current => ({ ...current, [name]: getApiErrorMessage(err, 'Failed to switch playlist.') }))
    },
    onSettled: () => setPendingSwitchName(null),
  })

  const createMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.create(name),
    onMutate: () => setErrors((current) => ({ ...current, create: null })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setNewName('')
      setShowCreate(false)
    },
    onError: (err: unknown) => {
      setErrors((current) => ({ ...current, create: getApiErrorMessage(err, 'Create failed.') }))
    },
  })

  const cloneMutation = useMutation({
    mutationFn: ({ name, sourceName }: { name: string; sourceName?: string }) =>
      playlistsApi.clone(name, sourceName),
    onMutate: () => setErrors((current) => ({ ...current, clone: null })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setCloneTarget(null)
      setCloneName('')
    },
    onError: (err: unknown) => {
      setErrors((current) => ({ ...current, clone: getApiErrorMessage(err, 'Clone failed.') }))
    },
  })

  const registerMutation = useMutation({
    mutationFn: (path: string) => playlistsApi.register(path),
    onMutate: () => setErrors((current) => ({ ...current, register: null })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setRegisterPath('')
      setShowRegister(false)
    },
    onError: (err: unknown) => {
      setErrors((current) => ({ ...current, register: getApiErrorMessage(err, 'Add existing failed.') }))
    },
  })

  const removeMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.removeKnown(name),
    onMutate: (name: string) => {
      setRemoveErrors(current => { const next = { ...current }; delete next[name]; return next })
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setRemoveConfirm(null)
    },
    onError: (err: unknown, name: string) => {
      setRemoveErrors(current => ({ ...current, [name]: getApiErrorMessage(err, 'Failed to remove playlist from the known list.') }))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (name: string) => playlistsApi.delete(name),
    onMutate: (name: string) => {
      setDeleteErrors(current => { const next = { ...current }; delete next[name]; return next })
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setDeleteConfirm(null)
    },
    onError: (err: unknown, name: string) => {
      setDeleteErrors(current => ({ ...current, [name]: getApiErrorMessage(err, 'Failed to delete playlist.') }))
    },
  })

  const saveMutation = useMutation({
    mutationFn: () => systemApi.savePlaylist(),
    onMutate: () => setErrors((current) => ({ ...current, save: null })),
    onError: (err: unknown) => {
      setErrors((current) => ({ ...current, save: getApiErrorMessage(err, 'Save failed.') }))
    },
  })

  const reloadMutation = useMutation({
    mutationFn: () => systemApi.reloadPlaylist(),
    onMutate: () => setErrors((current) => ({ ...current, reload: null })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['playlists'] })
      setReloadConfirmTrigger(null)
    },
    onError: (err: unknown) => {
      setErrors((current) => ({ ...current, reload: getApiErrorMessage(err, 'Reload failed.') }))
      setReloadConfirmTrigger(null)
    },
  })

  const pendingDeleteName = deleteMutation.isPending ? deleteMutation.variables : null
  const pendingRemoveName = removeMutation.isPending ? removeMutation.variables : null

  function closeRemoveModal() {
    if (removeConfirm) {
      setRemoveErrors(current => { const next = { ...current }; delete next[removeConfirm.name]; return next })
    }
    removeMutation.reset()
    setRemoveConfirm(null)
  }

  function closeDeleteModal() {
    if (deleteConfirm) {
      setDeleteErrors(current => { const next = { ...current }; delete next[deleteConfirm.name]; return next })
    }
    deleteMutation.reset()
    setDeleteConfirm(null)
  }

  function handleSave() {
    saveMutation.reset()
    saveMutation.mutate()
  }

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (errors.query) return <p className="text-red-400">{errors.query}</p>

  return (
    <>
      <PlaylistEditorTabs />
      <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Playlist Manager</h1>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-400">{playlists.length} playlists</span>
          <button
            onClick={handleSave}
            disabled={saveMutation.isPending}
            className="px-3 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded disabled:opacity-50"
            title="Write the active playlist to disk immediately"
          >
            {saveMutation.isPending ? 'Saving…' : 'Save to Disk'}
          </button>
          <button
            onClick={(event) => setReloadConfirmTrigger(event.currentTarget)}
            disabled={reloadMutation.isPending}
            className="px-3 py-1.5 bg-yellow-700 hover:bg-yellow-600 text-white text-sm rounded disabled:opacity-50"
            title="Reload the playlist from disk, stopping all active channel processing"
          >
            Reload from Disk
          </button>
          <button
            onClick={() => {
              setShowRegister(v => !v)
              setShowCreate(false)
              setErrors((current) => ({ ...current, register: null }))
            }}
            className="px-3 py-1.5 bg-indigo-700 hover:bg-indigo-600 text-white text-sm rounded"
          >
            {showRegister ? 'Cancel' : '+ Add Existing'}
          </button>
          <button
            onClick={() => {
              setShowCreate(v => !v)
              setShowRegister(false)
              setErrors((current) => ({ ...current, create: null }))
            }}
            className="px-3 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded"
          >
            {showCreate ? 'Cancel' : '+ New Playlist'}
          </button>
        </div>
      </div>

      {errors.save && <p className="text-red-400 text-sm">{errors.save}</p>}
      {errors.reload && <p className="text-red-400 text-sm">{errors.reload}</p>}
      {saveMutation.isSuccess && <p className="text-green-400 text-sm">Playlist saved to disk.</p>}

      {showRegister && (
        <div className="rounded-lg border border-indigo-700 bg-gray-900 p-4 space-y-3">
          <h2 className="text-white font-semibold text-sm">Add Existing Playlist</h2>
          <p className="text-xs text-gray-400">
            Register a playlist file that already exists on disk. You can enter an absolute path or a filename from the playlist directory.
          </p>
          {errors.register && <p className="text-red-400 text-sm">{errors.register}</p>}
          <div>
            <label className="block text-xs text-gray-400 mb-1">Path or filename *</label>
            <input
              value={registerPath}
              onChange={e => setRegisterPath(e.target.value)}
              placeholder="/path/to/playlist.xml"
              className="w-full bg-gray-800 border border-gray-700 rounded px-2 py-1 text-white text-sm"
            />
          </div>
          <div className="flex gap-2">
            <button
              onClick={() => {
                const trimmed = registerPath.trim()
                if (!trimmed) {
                  setErrors((current) => ({ ...current, register: 'Path or filename is required.' }))
                  return
                }
                registerMutation.mutate(trimmed)
              }}
              disabled={registerMutation.isPending}
              className="px-4 py-1.5 bg-indigo-700 hover:bg-indigo-600 text-white text-sm rounded disabled:opacity-50"
            >
              {registerMutation.isPending ? 'Adding…' : 'Add Existing'}
            </button>
            <button
              onClick={() => {
                setShowRegister(false)
                setRegisterPath('')
                setErrors((current) => ({ ...current, register: null }))
              }}
              className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {showCreate && (
        <div className="rounded-lg border border-blue-700 bg-gray-900 p-4 space-y-3">
          <h2 className="text-white font-semibold text-sm">New Playlist</h2>
          {errors.create && <p className="text-red-400 text-sm">{errors.create}</p>}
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
                if (!trimmed) {
                  setErrors((current) => ({ ...current, create: 'Name is required.' }))
                  return
                }
                createMutation.mutate(trimmed)
              }}
              disabled={createMutation.isPending}
              className="px-4 py-1.5 bg-blue-700 hover:bg-blue-600 text-white text-sm rounded disabled:opacity-50"
            >
              {createMutation.isPending ? 'Creating…' : 'Create'}
            </button>
            <button
              onClick={() => {
                setShowCreate(false)
                setNewName('')
                setErrors((current) => ({ ...current, create: null }))
              }}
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
          {errors.clone && <p className="text-red-400 text-sm">{errors.clone}</p>}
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
                if (!trimmed) {
                  setErrors((current) => ({ ...current, clone: 'Name is required.' }))
                  return
                }
                cloneMutation.mutate({ name: trimmed, sourceName: cloneTarget.name })
              }}
              disabled={cloneMutation.isPending}
              className="px-4 py-1.5 bg-yellow-700 hover:bg-yellow-600 text-white text-sm rounded disabled:opacity-50"
            >
              {cloneMutation.isPending ? 'Cloning…' : 'Clone'}
            </button>
            <button
              onClick={() => {
                setCloneTarget(null)
                setCloneName('')
                setErrors((current) => ({ ...current, clone: null }))
              }}
              className="px-4 py-1.5 bg-gray-700 hover:bg-gray-600 text-white text-sm rounded"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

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
                  <div className="flex flex-col items-end gap-1">
                    <div className="flex justify-end gap-2">
                      <button
                        onClick={() => switchMutation.mutate(p.name)}
                        disabled={
                          p.active ||
                          (switchMutation.isPending && pendingSwitchName !== null && pendingSwitchName !== p.name)
                        }
                        className="px-2 py-1 bg-green-900 hover:bg-green-800 text-white text-xs rounded disabled:opacity-40"
                      >
                        {switchMutation.isPending && pendingSwitchName === p.name ? 'Switching…' : 'Switch to'}
                      </button>
                      <button
                        onClick={() => {
                          setCloneTarget(p)
                          setCloneName('')
                          setErrors((current) => ({ ...current, clone: null }))
                        }}
                        className="px-2 py-1 bg-gray-700 hover:bg-gray-600 text-white text-xs rounded"
                      >
                        Clone
                      </button>
                      <button
                        onClick={(event) => setRemoveConfirm({ name: p.name, trigger: event.currentTarget })}
                        disabled={p.active || pendingRemoveName === p.name || pendingSwitchName === p.name || pendingDeleteName === p.name}
                        className="px-2 py-1 bg-orange-900 hover:bg-orange-800 text-white text-xs rounded disabled:opacity-40"
                        title="Remove this playlist from the known list without deleting the file from disk"
                      >
                        {pendingRemoveName === p.name ? 'Removing…' : 'Remove'}
                      </button>
                      <button
                        onClick={(event) => setDeleteConfirm({ name: p.name, trigger: event.currentTarget })}
                        disabled={p.active || pendingDeleteName === p.name || pendingSwitchName === p.name || pendingRemoveName === p.name}
                        className="px-2 py-1 bg-red-900 hover:bg-red-800 text-white text-xs rounded disabled:opacity-40"
                      >
                        {pendingDeleteName === p.name ? 'Deleting…' : 'Delete'}
                      </button>
                    </div>
                    {switchErrors[p.name] && <p className="text-red-400 text-xs">{switchErrors[p.name]}</p>}
                    {removeErrors[p.name] && <p className="text-red-400 text-xs">{removeErrors[p.name]}</p>}
                    {deleteErrors[p.name] && <p className="text-red-400 text-xs">{deleteErrors[p.name]}</p>}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}


      {removeConfirm && (
        <ConfirmationModal
          title="Remove playlist from known list?"
          description={`Remove "${removeConfirm.name}" from the playlist manager list? The file will remain on disk.`}
          confirmLabel="Remove"
          confirmBusy={removeMutation.isPending}
          errorMessage={removeErrors[removeConfirm.name] ?? null}
          restoreFocusTo={removeConfirm.trigger}
          onConfirm={() => removeMutation.mutate(removeConfirm.name)}
          onCancel={closeRemoveModal}
        />
      )}
      {deleteConfirm && (
        <ConfirmationModal
          title="Delete playlist?"
          description={deleteConfirm.name}
          confirmBusy={deleteMutation.isPending}
          errorMessage={deleteErrors[deleteConfirm.name] ?? null}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={() => deleteMutation.mutate(deleteConfirm.name)}
          onCancel={closeDeleteModal}
        />
      )}

      {reloadConfirmTrigger && (
        <ConfirmationModal
          title="Reload playlist from disk?"
          description="This will stop all active channel processing and reload the playlist from its last saved state on disk. Any unsaved changes will be lost."
          confirmLabel="Reload"
          confirmBusy={reloadMutation.isPending}
          errorMessage={errors.reload}
          restoreFocusTo={reloadConfirmTrigger}
          onConfirm={() => reloadMutation.mutate()}
          onCancel={() => setReloadConfirmTrigger(null)}
        />
      )}
      </div>
    </>
  )
}
