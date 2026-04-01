import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { iconsApi, type IconDTO } from '../api/client'

export function IconManager() {
  const queryClient = useQueryClient()

  const { data: icons = [], isLoading, error } = useQuery({
    queryKey: ['icons'],
    queryFn: iconsApi.getAll,
  })

  const setDefaultMutation = useMutation({
    mutationFn: (name: string) => iconsApi.setDefault(name),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['icons'] }),
  })

  const deleteMutation = useMutation({
    mutationFn: (name: string) => iconsApi.delete(name),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['icons'] }),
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
                      disabled={icon.defaultIcon || setDefaultMutation.isPending}
                      className="px-2 py-1 bg-blue-900 hover:bg-blue-800 text-white text-xs rounded disabled:opacity-40"
                    >
                      Set Default
                    </button>
                    <button
                      onClick={() => {
                        if (window.confirm(`Delete icon "${icon.name}"?`)) {
                          deleteMutation.mutate(icon.name)
                        }
                      }}
                      disabled={icon.standardIcon || icon.defaultIcon}
                      className="px-2 py-1 bg-red-900 hover:bg-red-800 text-white text-xs rounded disabled:opacity-40"
                    >
                      Delete
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
          </table>
          {setDefaultMutation.isError && (
            <p className="text-red-400 text-sm">
              {setDefaultMutation.error instanceof Error
                ? setDefaultMutation.error.message
                : 'Failed to set default icon.'}
            </p>
          )}
          {deleteMutation.isError && (
            <p className="text-red-400 text-sm">
              {deleteMutation.error instanceof Error
                ? deleteMutation.error.message
                : 'Failed to delete icon.'}
            </p>
          )}
        </>
      )}
    </div>
  )
}
