import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { getApiErrorMessage, iconsApi, type IconDTO } from '../api/client'

export function IconManager() {
  const queryClient = useQueryClient()
  const [pendingDefaultName, setPendingDefaultName] = useState<string | null>(null)
  const [pendingDeleteName, setPendingDeleteName] = useState<string | null>(null)
  const [defaultError, setDefaultError] = useState<string | null>(null)
  const [deleteError, setDeleteError] = useState<string | null>(null)

  const { data: icons = [], isLoading, error } = useQuery({
    queryKey: ['icons'],
    queryFn: iconsApi.getAll,
  })

  const setDefaultMutation = useMutation({
    mutationFn: (name: string) => iconsApi.setDefault(name),
    onMutate: (name: string) => {
      setDefaultError(null)
      setPendingDefaultName(name)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['icons'] }),
    onError: (error: unknown) => {
      setDefaultError(getApiErrorMessage(error, 'Failed to set default icon.'))
    },
    onSettled: () => setPendingDefaultName(null),
  })

  const deleteMutation = useMutation({
    mutationFn: (name: string) => iconsApi.delete(name),
    onMutate: (name: string) => {
      setDeleteError(null)
      setPendingDeleteName(name)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['icons'] }),
    onError: (error: unknown) => {
      setDeleteError(getApiErrorMessage(error, 'Failed to delete icon.'))
    },
    onSettled: () => setPendingDeleteName(null),
  })

  if (isLoading) return <p className="text-gray-400">Loading…</p>
  if (error) return <p className="text-red-400">Failed to load icons.</p>

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-white">Icon Manager</h1>
        <span className="text-sm text-gray-400">{icons.length} icons</span>
      </div>

      {icons.length === 0 ? (
        <p className="text-gray-500 text-sm">No icons found.</p>
      ) : (
        <>
          <table className="w-full text-sm">
          <thead>
            <tr className="text-xs text-gray-500 uppercase border-b border-gray-800">
              <th className="text-left pb-2 pr-4">Name</th>
              <th className="text-left pb-2 pr-4">Path</th>
              <th className="text-left pb-2 pr-4">Flags</th>
              <th className="pb-2" />
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-800">
            {icons.map((icon: IconDTO) => (
              <tr key={icon.name} className="text-gray-300">
                <td className="py-2 pr-4 font-medium">{icon.name}</td>
                <td className="py-2 pr-4 font-mono text-xs text-gray-500 max-w-xs truncate">{icon.path}</td>
                <td className="py-2 pr-4">
                  <div className="flex gap-1.5 flex-wrap">
                    {icon.defaultIcon && (
                      <span className="text-xs font-semibold text-blue-400 bg-blue-900/40 rounded px-1.5 py-0.5">
                        Default
                      </span>
                    )}
                    {icon.standardIcon && (
                      <span className="text-xs text-gray-400 bg-gray-800 rounded px-1.5 py-0.5">
                        Standard
                      </span>
                    )}
                  </div>
                </td>
                <td className="py-2">
                  <div className="flex justify-end gap-2">
                    <button
                      onClick={() => setDefaultMutation.mutate(icon.name)}
                      disabled={icon.defaultIcon || pendingDefaultName === icon.name || pendingDeleteName === icon.name}
                      className="px-2 py-1 bg-blue-900 hover:bg-blue-800 text-white text-xs rounded disabled:opacity-40"
                    >
                      {pendingDefaultName === icon.name ? 'Setting…' : 'Set Default'}
                    </button>
                    <button
                      onClick={() => {
                        if (window.confirm(`Delete icon "${icon.name}"?`)) {
                          deleteMutation.mutate(icon.name)
                        }
                      }}
                      disabled={icon.standardIcon || icon.defaultIcon || pendingDeleteName === icon.name || pendingDefaultName === icon.name}
                      className="px-2 py-1 bg-red-900 hover:bg-red-800 text-white text-xs rounded disabled:opacity-40"
                    >
                      {pendingDeleteName === icon.name ? 'Deleting…' : 'Delete'}
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
          </table>
          {defaultError && <p className="text-red-400 text-sm">{defaultError}</p>}
          {deleteError && <p className="text-red-400 text-sm">{deleteError}</p>}
        </>
      )}
    </div>
  )
}
