import { cloneElement, isValidElement, useEffect, useId, useMemo, useReducer, useRef } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getApiErrorMessage, iconsApi, type IconDTO, type UpdateIconRequest } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'

type EditorMode = 'view' | 'create' | 'edit'
const ICON_PREVIEW_BATCH_SIZE = 6

interface IconDraft {
  originalName: string | null
  name: string
  file: File | null
  setAsDefault: boolean
}

interface ConfirmingIconState {
  icon: IconDTO
  trigger: HTMLElement | null
}

interface IconManagerState {
  searchTerm: string
  selectedIconName: string | null
  editorMode: EditorMode
  draft: IconDraft
  mutationError: string | null
  confirmingIcon: ConfirmingIconState | null
  previewUrls: Record<string, string>
  draftPreviewUrl: string | null
}

type IconManagerAction =
  | { type: 'patch'; value: Partial<IconManagerState> }
  | { type: 'setDraft'; value: IconDraft }
  | { type: 'patchDraft'; value: Partial<IconDraft> }

function createEmptyDraft(): IconDraft {
  return {
    originalName: null,
    name: '',
    file: null,
    setAsDefault: false,
  }
}

function createEditDraft(icon: IconDTO): IconDraft {
  return {
    originalName: icon.name,
    name: icon.name,
    file: null,
    setAsDefault: icon.defaultIcon,
  }
}

function createInitialIconManagerState(): IconManagerState {
  return {
    searchTerm: '',
    selectedIconName: null,
    editorMode: 'view',
    draft: createEmptyDraft(),
    mutationError: null,
    confirmingIcon: null,
    previewUrls: {},
    draftPreviewUrl: null,
  }
}

function iconManagerReducer(state: IconManagerState, action: IconManagerAction): IconManagerState {
  switch (action.type) {
    case 'patch':
      return { ...state, ...action.value }
    case 'setDraft':
      return { ...state, draft: action.value }
    case 'patchDraft':
      return { ...state, draft: { ...state.draft, ...action.value } }
    default:
      return state
  }
}

/**
 * Returns true only for non-default custom icons.
 * Built-in icons are never editable and the active default custom icon stays locked until
 * another icon is made default.
 */
function isEditableNonDefaultCustomIcon(icon: IconDTO) {
  return !icon.standardIcon && !icon.defaultIcon
}

/**
 * Returns true for any non-standard icon, including the default custom icon.
 * IconDTO.standardIcon identifies built-in assets while IconDTO.defaultIcon identifies the active default icon.
 */
function isCustomIcon(icon: IconDTO) {
  return !icon.standardIcon
}

function getIconKind(icon: IconDTO) {
  if (icon.defaultIcon) {
    return 'Default'
  }

  if (icon.standardIcon) {
    return 'Standard'
  }

  return 'Custom'
}

function extractFileName(path: string) {
  const segments = path.split(/[\\/]/)
  return segments[segments.length - 1] ?? path
}

function formatIconSource(icon: IconDTO) {
  return icon.path.startsWith('images') ? 'Built-in asset' : extractFileName(icon.path)
}

function matchesSearch(icon: IconDTO, query: string) {
  const normalized = query.trim().toLowerCase()

  if (!normalized) {
    return true
  }

  return [icon.name, icon.path, getIconKind(icon), formatIconSource(icon)]
    .some((value) => value.toLowerCase().includes(normalized))
}

export function IconManager() {
  const queryClient = useQueryClient()
  const [state, dispatch] = useReducer(iconManagerReducer, undefined, createInitialIconManagerState)
  const createdUrlsRef = useRef<string[]>([])

  const {
    searchTerm,
    selectedIconName,
    editorMode,
    draft,
    mutationError,
    confirmingIcon,
    previewUrls,
    draftPreviewUrl,
  } = state

  const { data: icons = [], isLoading, error } = useQuery({
    queryKey: ['icons'],
    queryFn: iconsApi.getAll,
  })

  const filteredIcons = useMemo(
    () => icons.filter((icon) => matchesSearch(icon, searchTerm)),
    [icons, searchTerm],
  )

  const selectedIcon = useMemo(
    () => icons.find((icon) => icon.name === selectedIconName) ?? null,
    [icons, selectedIconName],
  )

  const defaultIcon = useMemo(
    () => icons.find((icon) => icon.defaultIcon) ?? null,
    [icons],
  )

  useEffect(() => {
    if (editorMode === 'create') {
      return
    }

    if (selectedIconName && icons.some((icon) => icon.name === selectedIconName)) {
      return
    }

    dispatch({ type: 'patch', value: { selectedIconName: icons[0]?.name ?? null } })
  }, [editorMode, icons, selectedIconName])

  useEffect(() => {
    const revokeCreatedUrls = () => {
      createdUrlsRef.current.forEach((url) => URL.revokeObjectURL(url))
      createdUrlsRef.current = []
    }

    if (icons.length === 0) {
      revokeCreatedUrls()
      dispatch({ type: 'patch', value: { previewUrls: {} } })
      return
    }

    // Revoke all URLs from the previous run before creating new ones.
    revokeCreatedUrls()

    let active = true

    void (async () => {
      const next: Record<string, string> = {}

      for (let index = 0; index < icons.length; index += ICON_PREVIEW_BATCH_SIZE) {
        const batch = icons.slice(index, index + ICON_PREVIEW_BATCH_SIZE)

        await Promise.all(batch.map(async (icon) => {
          try {
            const blob = await iconsApi.getImage(icon.name)
            const objectUrl = URL.createObjectURL(blob)

            if (!active) {
              URL.revokeObjectURL(objectUrl)
              return
            }

            createdUrlsRef.current.push(objectUrl)
            next[icon.name] = objectUrl
          } catch (error) {
            console.warn('IconManager: failed to load icon preview', {
              iconName: icon.name,
              iconPath: icon.path,
              error,
            })
            // Keep the icon row available even if its preview cannot be loaded.
          }
        }))

        if (!active) {
          return
        }
      }

      if (active) {
        dispatch({ type: 'patch', value: { previewUrls: next } })
      }
    })()

    return () => {
      active = false
      revokeCreatedUrls()
    }
  }, [icons])

  useEffect(() => {
    if (!draft.file) {
      dispatch({ type: 'patch', value: { draftPreviewUrl: null } })
      return
    }

    const objectUrl = URL.createObjectURL(draft.file)
    dispatch({ type: 'patch', value: { draftPreviewUrl: objectUrl } })

    return () => {
      URL.revokeObjectURL(objectUrl)
    }
  }, [draft.file])

  const createMutation = useMutation({
    mutationFn: ({ name, file, setAsDefault }: { name: string; file: File; setAsDefault: boolean }) =>
      iconsApi.create({ name, file, setAsDefault }),
    onMutate: () => dispatch({ type: 'patch', value: { mutationError: null } }),
    onSuccess: (icon) => {
      void queryClient.invalidateQueries({ queryKey: ['icons'] })
      dispatch({
        type: 'patch',
        value: { selectedIconName: icon.name, editorMode: 'view', draft: createEmptyDraft() },
      })
    },
    onError: (errorValue: unknown) => {
      dispatch({ type: 'patch', value: { mutationError: getApiErrorMessage(errorValue, 'Failed to upload icon.') } })
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ name, request }: { name: string; request: UpdateIconRequest }) =>
      iconsApi.update(name, request),
    onMutate: () => dispatch({ type: 'patch', value: { mutationError: null } }),
    onSuccess: (icon) => {
      void queryClient.invalidateQueries({ queryKey: ['icons'] })
      dispatch({
        type: 'patch',
        value: { selectedIconName: icon.name, editorMode: 'view', draft: createEmptyDraft() },
      })
    },
    onError: (errorValue: unknown) => {
      dispatch({ type: 'patch', value: { mutationError: getApiErrorMessage(errorValue, 'Failed to update icon.') } })
    },
  })

  const setDefaultMutation = useMutation({
    mutationFn: (name: string) => iconsApi.setDefault(name),
    onMutate: () => dispatch({ type: 'patch', value: { mutationError: null } }),
    onSuccess: (icon) => {
      void queryClient.invalidateQueries({ queryKey: ['icons'] })
      dispatch({ type: 'patch', value: { selectedIconName: icon.name, editorMode: 'view' } })
    },
    onError: (errorValue: unknown) => {
      dispatch({ type: 'patch', value: { mutationError: getApiErrorMessage(errorValue, 'Failed to set default icon.') } })
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (name: string) => iconsApi.delete(name),
    onMutate: () => dispatch({ type: 'patch', value: { mutationError: null } }),
    onSuccess: (_value, deletedName) => {
      void queryClient.invalidateQueries({ queryKey: ['icons'] })
      if (selectedIconName === deletedName) {
        dispatch({ type: 'patch', value: { selectedIconName: null, editorMode: 'view' } })
      }
      dispatch({ type: 'patch', value: { confirmingIcon: null } })
    },
    onError: (errorValue: unknown) => {
      dispatch({ type: 'patch', value: { mutationError: getApiErrorMessage(errorValue, 'Failed to delete icon.') } })
    },
  })

  function selectIcon(icon: IconDTO) {
    dispatch({
      type: 'patch',
      value: { selectedIconName: icon.name, editorMode: 'view', draft: createEmptyDraft(), mutationError: null },
    })
  }

  function startCreate() {
    dispatch({ type: 'patch', value: { editorMode: 'create', draft: createEmptyDraft(), mutationError: null } })
  }

  function startEdit(icon: IconDTO) {
    dispatch({
      type: 'patch',
      value: { selectedIconName: icon.name, editorMode: 'edit', draft: createEditDraft(icon), mutationError: null },
    })
  }

  function resetDraft() {
    if (editorMode === 'edit' && selectedIcon) {
      dispatch({ type: 'patch', value: { draft: createEditDraft(selectedIcon), mutationError: null } })
      return
    }

    if (editorMode === 'create') {
      dispatch({ type: 'patch', value: { draft: createEmptyDraft(), mutationError: null } })
    }
  }

  function handleSave() {
    const trimmedName = draft.name.trim()

    if (!trimmedName) {
      dispatch({ type: 'patch', value: { mutationError: 'Icon name is required.' } })
      return
    }

    if (editorMode === 'create') {
      if (!draft.file) {
        dispatch({ type: 'patch', value: { mutationError: 'Choose an image file to upload.' } })
        return
      }

      createMutation.mutate({
        name: trimmedName,
        file: draft.file,
        setAsDefault: draft.setAsDefault,
      })
      return
    }

    if (editorMode === 'edit' && draft.originalName) {
      const renamed = trimmedName !== draft.originalName

      if (!renamed && !draft.file) {
        dispatch({ type: 'patch', value: { mutationError: 'Change the name or choose a replacement image.' } })
        return
      }

      updateMutation.mutate({
        name: draft.originalName,
        request: {
          newName: renamed ? trimmedName : undefined,
          file: draft.file ?? undefined,
        },
      })
    }
  }

  function handleDelete(icon: IconDTO, trigger: HTMLButtonElement | null) {
    dispatch({ type: 'patch', value: { confirmingIcon: { icon, trigger } } })
  }

  function handleConfirmDelete() {
    if (!confirmingIcon) {
      return
    }

    deleteMutation.mutate(confirmingIcon.icon.name)
  }

  function handleCancelDelete() {
    if (deleteMutation.isPending) {
      return
    }

    dispatch({ type: 'patch', value: { confirmingIcon: null } })
  }

  const pendingDefaultName = setDefaultMutation.isPending ? setDefaultMutation.variables : null
  const pendingDeleteName = deleteMutation.isPending ? deleteMutation.variables : null
  const customIconCount = icons.filter(isCustomIcon).length
  const standardIconCount = icons.filter((icon) => icon.standardIcon).length
  const selectedPreviewUrl = draftPreviewUrl ?? (selectedIcon ? previewUrls[selectedIcon.name] ?? null : null)

  if (isLoading) {
    return <p className="text-gray-400">Loading…</p>
  }

  if (error) {
    return <p className="text-red-400">Failed to load icons.</p>
  }

  return (
    <div className="space-y-4 min-h-0">
      <div className="flex flex-col gap-3 xl:flex-row xl:items-end xl:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Icon Manager</h1>
          <p className="mt-1 text-sm text-gray-500">
            Preview built-in and custom icons, upload new assets, and replace custom icon images without dropping back to the desktop editor.
          </p>
        </div>
        <div className="flex flex-wrap gap-2 xl:justify-end">
          <input
            value={searchTerm}
            onChange={(event) => dispatch({ type: 'patch', value: { searchTerm: event.target.value } })}
            placeholder="Search icon names or paths…"
            className="min-w-72 rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
          <button
            onClick={startCreate}
            className="rounded bg-blue-700 px-3 py-2 text-sm text-white transition-colors hover:bg-blue-600"
          >
            + Upload Icon
          </button>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <SummaryCard label="Total Icons" value={String(icons.length)} />
        <SummaryCard label="Custom Icons" value={String(customIconCount)} />
        <SummaryCard label="Built-In Icons" value={String(standardIconCount)} />
        <SummaryCard label="Default Icon" value={defaultIcon?.name ?? 'Unassigned'} />
      </div>

      <div className="grid gap-4 min-h-0 xl:grid-cols-[minmax(0,1.15fr)_minmax(380px,0.85fr)]">
        <section className="min-w-0 overflow-hidden rounded-lg border border-gray-800 bg-gray-950">
          <div className="flex items-center justify-between border-b border-gray-800 bg-gray-900 px-4 py-3">
            <span className="text-sm font-medium text-white">Available Icons</span>
            <span className="text-xs text-gray-400">{filteredIcons.length} shown</span>
          </div>

          {filteredIcons.length === 0 ? (
            <p className="p-4 text-sm text-gray-500">No icons match the current filter.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-gray-900 text-xs uppercase tracking-wide text-gray-400">
                  <tr>
                    <th className="px-4 py-3 text-left">Preview</th>
                    <th className="px-4 py-3 text-left">Name</th>
                    <th className="px-4 py-3 text-left">Source</th>
                    <th className="px-4 py-3 text-left">Type</th>
                    <th className="px-4 py-3 text-left">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-800">
                  {filteredIcons.map((icon) => (
                    <tr
                      key={icon.name}
                      className={`cursor-pointer transition-colors ${selectedIconName === icon.name ? 'bg-blue-950/40' : 'bg-gray-950 hover:bg-gray-900'}`}
                      onClick={() => selectIcon(icon)}
                    >
                      <td className="px-4 py-3">
                        <IconPreview src={previewUrls[icon.name] ?? null} label={icon.name} compact />
                      </td>
                      <td className="px-4 py-3 font-medium text-white">{icon.name}</td>
                      <td className="px-4 py-3 text-sm text-gray-400">{formatIconSource(icon)}</td>
                      <td className="px-4 py-3">
                        <span className={`rounded-full px-2 py-1 text-xs ${icon.defaultIcon ? 'bg-blue-950 text-blue-300' : icon.standardIcon ? 'bg-gray-800 text-gray-300' : 'bg-emerald-950 text-emerald-300'}`}>
                          {getIconKind(icon)}
                        </span>
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap gap-2" onClick={(event) => event.stopPropagation()}>
                          <button
                            onClick={() => setDefaultMutation.mutate(icon.name)}
                            disabled={icon.defaultIcon || pendingDefaultName === icon.name || pendingDeleteName === icon.name}
                            className="rounded bg-blue-900 px-2 py-1 text-xs text-white transition-colors hover:bg-blue-800 disabled:opacity-40"
                          >
                            {pendingDefaultName === icon.name ? 'Setting…' : 'Set Default'}
                          </button>
                          <button
                            onClick={(event) => handleDelete(icon, event.currentTarget)}
                            disabled={icon.standardIcon || icon.defaultIcon || pendingDeleteName === icon.name || pendingDefaultName === icon.name}
                            className="rounded bg-red-900 px-2 py-1 text-xs text-white transition-colors hover:bg-red-800 disabled:opacity-40"
                          >
                            {pendingDeleteName === icon.name ? 'Deleting…' : 'Delete'}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="min-w-0 rounded-lg border border-gray-800 bg-gray-900 p-4 space-y-4">
          {(editorMode === 'create' || (editorMode === 'edit' && selectedIcon)) ? (
            <>
              <div className="flex items-start justify-between gap-4">
                <div>
                  <h2 className="text-lg font-semibold text-white">
                    {editorMode === 'create' ? 'Upload New Icon' : 'Edit Custom Icon'}
                  </h2>
                  <p className="mt-1 text-sm text-gray-500">
                    {editorMode === 'create'
                      ? 'Add a named custom icon asset to the shared icon library.'
                      : 'Rename this custom icon and optionally replace its underlying image file.'}
                  </p>
                </div>
                <span className="rounded-full bg-gray-800 px-2 py-1 text-xs text-gray-300">
                  {editorMode === 'create' ? 'Creating' : 'Editing'}
                </span>
              </div>

              {mutationError && <p className="text-sm text-red-400">{mutationError}</p>}

              <div className="rounded-lg border border-gray-800 bg-gray-950 p-4">
                <IconPreview src={draftPreviewUrl ?? (selectedIcon ? previewUrls[selectedIcon.name] ?? null : null)} label={draft.name || selectedIcon?.name || 'Icon preview'} large />
              </div>

              <div className="space-y-3 rounded-lg border border-gray-800 bg-gray-950 p-4">
                <Field label="Icon Name *">
                  <input
                    value={draft.name}
                    onChange={(event) => dispatch({ type: 'patchDraft', value: { name: event.target.value } })}
                    className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
                  />
                </Field>

                <Field label={editorMode === 'create' ? 'Image File *' : 'Replacement Image'}>
                  <input
                    type="file"
                    accept="image/png,image/jpeg,image/gif"
                    onChange={(event) => dispatch({ type: 'patchDraft', value: { file: event.target.files?.[0] ?? null } })}
                    className="block w-full text-sm text-gray-300 file:mr-3 file:rounded file:border-0 file:bg-blue-900 file:px-3 file:py-2 file:text-sm file:font-medium file:text-white hover:file:bg-blue-800"
                  />
                </Field>

                <p className="text-xs text-gray-500">
                  Supported formats: PNG, JPEG, and GIF.
                  {editorMode === 'edit' ? ' Leave the file picker blank to keep the existing image.' : ''}
                </p>

                {editorMode === 'create' && (
                  <label className="flex items-start gap-3 rounded border border-gray-800 bg-gray-900 px-3 py-3 text-sm text-gray-200">
                    <input
                      type="checkbox"
                      checked={draft.setAsDefault}
                      onChange={(event) => dispatch({ type: 'patchDraft', value: { setAsDefault: event.target.checked } })}
                      className="mt-0.5 h-4 w-4 rounded"
                    />
                    <span>
                      <span className="block font-medium text-white">Set as default after upload</span>
                      <span className="mt-1 block text-xs text-gray-500">
                        Use the uploaded icon as the fallback icon for aliases that do not specify one.
                      </span>
                    </span>
                  </label>
                )}
              </div>

              <div className="flex flex-wrap gap-2">
                <button
                  onClick={handleSave}
                  disabled={createMutation.isPending || updateMutation.isPending}
                  className="rounded bg-blue-700 px-4 py-2 text-sm text-white transition-colors hover:bg-blue-600 disabled:opacity-50"
                >
                  {createMutation.isPending || updateMutation.isPending
                    ? 'Saving…'
                    : editorMode === 'create'
                      ? 'Upload Icon'
                      : 'Save Changes'}
                </button>
                <button
                  onClick={resetDraft}
                  disabled={createMutation.isPending || updateMutation.isPending}
                  className="rounded bg-gray-800 px-4 py-2 text-sm text-white transition-colors hover:bg-gray-700 disabled:opacity-50"
                >
                  Reset
                </button>
                <button
                  onClick={() => {
                    dispatch({ type: 'patch', value: { editorMode: 'view', draft: createEmptyDraft(), mutationError: null } })
                  }}
                  className="rounded bg-gray-800 px-4 py-2 text-sm text-white transition-colors hover:bg-gray-700"
                >
                  Cancel
                </button>
              </div>
            </>
          ) : selectedIcon ? (
            <>
              <div className="flex items-start justify-between gap-4">
                <div>
                  <h2 className="text-lg font-semibold text-white">{selectedIcon.name}</h2>
                  <p className="mt-1 text-sm text-gray-500">
                    Review icon details, preview the current image, and manage default/delete actions from one place.
                  </p>
                </div>
                <span className={`rounded-full px-2 py-1 text-xs ${selectedIcon.defaultIcon ? 'bg-blue-950 text-blue-300' : selectedIcon.standardIcon ? 'bg-gray-800 text-gray-300' : 'bg-emerald-950 text-emerald-300'}`}>
                  {getIconKind(selectedIcon)}
                </span>
              </div>

              {mutationError && <p className="text-sm text-red-400">{mutationError}</p>}

              <div className="rounded-lg border border-gray-800 bg-gray-950 p-4">
                <IconPreview src={selectedPreviewUrl} label={selectedIcon.name} large />
              </div>

              <div className="space-y-3 rounded-lg border border-gray-800 bg-gray-950 p-4">
                <SummaryCard label="Source" value={formatIconSource(selectedIcon)} />
                <SummaryCard label="Path" value={selectedIcon.path} />
              </div>

              {selectedIcon.standardIcon ? (
                <div className="rounded border border-gray-800 bg-gray-950 p-3 text-sm text-gray-300">
                  Built-in icons can be previewed and set as default, but they cannot be renamed or deleted from the web console.
                </div>
              ) : selectedIcon.defaultIcon ? (
                <div className="rounded border border-blue-900 bg-blue-950/40 p-3 text-sm text-blue-200">
                  This custom icon is currently the default. Set a different default icon before editing or deleting it.
                </div>
              ) : (
                <div className="rounded border border-emerald-900 bg-emerald-950/30 p-3 text-sm text-emerald-200">
                  This is a custom icon, so you can rename it or replace its uploaded image.
                </div>
              )}

              <div className="flex flex-wrap gap-2">
                <button
                  onClick={() => startCreate()}
                  className="rounded bg-blue-700 px-4 py-2 text-sm text-white transition-colors hover:bg-blue-600"
                >
                  Upload Another Icon
                </button>
                {isEditableNonDefaultCustomIcon(selectedIcon) && (
                  <button
                    onClick={() => startEdit(selectedIcon)}
                    className="rounded bg-gray-800 px-4 py-2 text-sm text-white transition-colors hover:bg-gray-700"
                  >
                    Edit Icon
                  </button>
                )}
                {selectedIcon.defaultIcon && !selectedIcon.standardIcon && (
                  <span className="self-center text-xs text-blue-300">
                    Select another default icon to unlock editing for this custom icon.
                  </span>
                )}
                <button
                  onClick={() => setDefaultMutation.mutate(selectedIcon.name)}
                  disabled={selectedIcon.defaultIcon || pendingDefaultName === selectedIcon.name}
                  className="rounded bg-blue-900 px-4 py-2 text-sm text-white transition-colors hover:bg-blue-800 disabled:opacity-40"
                >
                  {pendingDefaultName === selectedIcon.name ? 'Setting…' : 'Set Default'}
                </button>
                <button
                  onClick={(event) => handleDelete(selectedIcon, event.currentTarget)}
                  disabled={selectedIcon.standardIcon || selectedIcon.defaultIcon || pendingDeleteName === selectedIcon.name}
                  className="rounded bg-red-900 px-4 py-2 text-sm text-white transition-colors hover:bg-red-800 disabled:opacity-40"
                >
                  {pendingDeleteName === selectedIcon.name ? 'Deleting…' : 'Delete'}
                </button>
              </div>
            </>
          ) : (
            <div className="flex h-full min-h-96 items-center justify-center rounded-lg border border-dashed border-gray-800 bg-gray-950 text-center text-sm text-gray-500">
              Select an icon to inspect it, or upload a new custom icon.
            </div>
          )}
        </section>
      </div>

      {confirmingIcon && (
        <ConfirmationModal
          title="Delete icon"
          description={`Delete icon "${confirmingIcon.icon.name}"?`}
          confirmLabel="Delete"
          confirmBusy={deleteMutation.isPending}
          errorMessage={deleteMutation.isError
            ? getApiErrorMessage(deleteMutation.error, `Failed to delete icon "${confirmingIcon.icon.name}".`)
            : null}
          restoreFocusTo={confirmingIcon.trigger}
          onConfirm={handleConfirmDelete}
          onCancel={handleCancelDelete}
        />
      )}
    </div>
  )
}

function SummaryCard({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-gray-800 bg-gray-950 px-3 py-2">
      <div className="text-[11px] uppercase tracking-wide text-gray-500">{label}</div>
      <div className="mt-1 break-all text-sm text-white">{value}</div>
    </div>
  )
}

function Field({ label, children }: { label: string; children: React.ReactElement<{ id?: string }> }) {
  const id = useId()
  return (
    <label htmlFor={id} className="block space-y-1">
      <span className="text-xs text-gray-400">{label}</span>
      {isValidElement<{ id?: string }>(children)
        ? cloneElement(children, { id })
        : children}
    </label>
  )
}

function IconPreview({
  src,
  label,
  compact = false,
  large = false,
}: {
  src: string | null
  label: string
  compact?: boolean
  large?: boolean
}) {
  const sizeClass = large
    ? 'h-40 w-full rounded-lg'
    : compact
      ? 'h-10 w-10 rounded'
      : 'h-16 w-16 rounded-md'

  return (
    <div className={`flex items-center justify-center overflow-hidden border border-gray-800 bg-gray-900 ${sizeClass}`}>
      {src ? (
        <img
          src={src}
          alt={label}
          className={`h-full w-full ${large ? 'object-contain p-3' : 'object-contain p-1'}`}
        />
      ) : (
        <span className="px-2 text-center text-[11px] uppercase tracking-wide text-gray-500">Preview unavailable</span>
      )}
    </div>
  )
}
