import { useCallback, useEffect, useMemo, useRef, useState, type MutableRefObject, type ReactNode } from 'react'
import { useBlocker, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  aliasesApi,
  getApiErrorMessage,
  iconsApi,
  type AliasActionDTO,
  type AliasDTO,
  type AliasIdentifierDTO,
  type AliasRequest,
} from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { PlaylistEditorTabs } from '../components/PlaylistEditorTabs'

const COLOR_HEX_RE = /^#[0-9A-Fa-f]{3}$|^#[0-9A-Fa-f]{6}$|^#[0-9A-Fa-f]{8}$/

/** Lightweight recursive deep equality – handles plain objects and arrays only. */
function deepEqual(a: unknown, b: unknown): boolean {
  if (a === b) return true
  if (a === null || b === null || typeof a !== 'object' || typeof b !== 'object') return false
  if (Array.isArray(a) !== Array.isArray(b)) return false
  const aObj = a as Record<string, unknown>
  const bObj = b as Record<string, unknown>
  const aKeys = Object.keys(aObj)
  const bKeys = Object.keys(bObj)
  if (aKeys.length !== bKeys.length) return false
  return aKeys.every(key => deepEqual(aObj[key], bObj[key]))
}
// Intentionally module-scoped warning dedupe state: non-critical if concurrent renders race,
// and bounded by MAX_WARNED_ALIAS_FALLBACK_KEYS to avoid unbounded growth. Eviction is insertion-order only (not
// true LRU); we intentionally do not reorder existing keys on access. NEW_ALIAS_KEY marks local draft rows.
const MAX_WARNED_ALIAS_FALLBACK_KEYS = 500
const warnedFallbackKeys = new Set<string>()
const NEW_ALIAS_KEY = '__new_alias__'
const WRITABLE_IDENTIFIER_TYPES = [
  'TALKGROUP',
  'TALKGROUP_RANGE',
  'RADIO_ID',
  'RADIO_ID_RANGE',
  'P25_FULLY_QUALIFIED_TALKGROUP',
  'P25_FULLY_QUALIFIED_RADIO_ID',
  'ESN',
  'BROADCAST_CHANNEL',
] as const
const TALKGROUP_PROTOCOL_OPTIONS = ['AM', 'APCO25', 'DMR', 'FLEETSYNC', 'LTR', 'LTR_NET', 'MDC1200', 'MPT1327', 'NBFM', 'PASSPORT'] as const
const RADIO_ID_PROTOCOL_OPTIONS = ['APCO25', 'DMR', 'PASSPORT'] as const
const WRITABLE_ACTION_TYPES = ['BEEP', 'CLIP', 'SCRIPT'] as const
const PRIORITY_OPTIONS: Array<{ value: number; label: string }> = [
  { value: 100, label: 'Default (100)' },
  { value: -1, label: 'Do Not Monitor (-1)' },
  ...Array.from({ length: 99 }, (_, index) => {
    const value = index + 1
    return { value, label: `Priority ${value}` }
  }),
]

type WritableIdentifierType = (typeof WRITABLE_IDENTIFIER_TYPES)[number]
type WritableActionType = (typeof WRITABLE_ACTION_TYPES)[number]

interface EditableAliasIdentifier {
  id: string
  type: WritableIdentifierType
  protocol: string
  value: string
  minValue: string
  maxValue: string
  wacn: string
  system: string
  esn: string
  channelName: string
}

interface AliasDraft {
  uuid: string | null
  name: string
  aliasListName: string
  group: string
  colorHex: string
  iconName: string
  identifiers: EditableAliasIdentifier[]
  unsupportedIdentifiers: AliasIdentifierDTO[]
  priority: number
  recordable: boolean
  actions: AliasActionDTO[]
}

function formatIdentifier(id: AliasIdentifierDTO): string {
  const type = id.type ?? 'UNKNOWN'
  if (id.value !== null && id.value !== undefined && id.protocol) {
    return `${id.protocol}:${id.value}`
  }
  if (id.minValue !== null && id.minValue !== undefined && id.maxValue !== null && id.maxValue !== undefined && id.protocol) {
    return `${id.protocol}:${id.minValue}–${id.maxValue}`
  }
  if (id.esn) return `ESN:${id.esn}`
  if (id.channelName) return id.channelName
  if (id.dcsCode) return `DCS:${id.dcsCode}`
  if (id.displayValue) return id.displayValue
  if (id.status !== null && id.status !== undefined) return `${type}:${id.status}`
  return type
}

function getAliasRowKey(alias: AliasDTO): string {
  if (alias.uuid) {
    return alias.uuid
  }

  const fallbackKey = `${alias.aliasListName ?? ''}:${alias.name ?? ''}:${JSON.stringify([...(alias.identifiers ?? [])].map(formatIdentifier).sort())}`

  if (!warnedFallbackKeys.has(fallbackKey)) {
    if (warnedFallbackKeys.size >= MAX_WARNED_ALIAS_FALLBACK_KEYS) {
      const oldestKey = warnedFallbackKeys.values().next().value
      if (oldestKey) {
        warnedFallbackKeys.delete(oldestKey)
      }
    }

    warnedFallbackKeys.add(fallbackKey)
    console.warn('AliasList: missing alias uuid, using fallback row key', {
      name: alias.name,
      aliasListName: alias.aliasListName,
      fallbackKey,
    })
  }

  return fallbackKey
}

function formatAction(action: AliasActionDTO): string {
  if (action.type === 'CLIP' && action.path) {
    return `CLIP: ${action.path}`
  }

  if (action.type === 'SCRIPT' && action.script) {
    return `SCRIPT: ${action.script}`
  }

  return action.type ?? 'UNKNOWN'
}

function isWritableIdentifierType(type: string | null | undefined): type is WritableIdentifierType {
  return typeof type === 'string' && (WRITABLE_IDENTIFIER_TYPES as readonly string[]).includes(type)
}

function isWritableIdentifier(identifier: AliasIdentifierDTO): boolean {
  return isWritableIdentifierType(identifier.type)
}

function isWritableActionType(type: string | null | undefined): type is WritableActionType {
  return typeof type === 'string' && (WRITABLE_ACTION_TYPES as readonly string[]).includes(type)
}

function createEditableAction(type: WritableActionType = 'BEEP'): AliasActionDTO {
  return {
    type,
    path: type === 'CLIP' ? '' : null,
    script: type === 'SCRIPT' ? '' : null,
  }
}

function toEditableAction(action: AliasActionDTO): AliasActionDTO {
  const type = isWritableActionType(action.type) ? action.type : 'BEEP'

  return {
    type,
    path: type === 'CLIP' ? action.path ?? '' : null,
    script: type === 'SCRIPT' ? action.script ?? '' : null,
  }
}

function formatPriorityLabel(priority: number): string {
  if (priority === 100) {
    return 'Default'
  }

  if (priority === -1) {
    return 'Do Not Monitor'
  }

  return `P${priority}`
}

function isDraftStreamable(draft: AliasDraft): boolean {
  return draft.identifiers.some((identifier) => (
    identifier.type === 'BROADCAST_CHANNEL' && identifier.channelName.trim().length > 0
  ))
}

function getProtocolOptions(type: WritableIdentifierType): readonly string[] {
  switch (type) {
    case 'TALKGROUP':
    case 'TALKGROUP_RANGE':
      return TALKGROUP_PROTOCOL_OPTIONS
    case 'RADIO_ID':
    case 'RADIO_ID_RANGE':
      return RADIO_ID_PROTOCOL_OPTIONS
    default:
      return []
  }
}

function createEditableIdentifierId(sequenceRef: MutableRefObject<number>): string {
  sequenceRef.current += 1
  return `identifier-${sequenceRef.current}`
}

function createEditableIdentifier(
  sequenceRef: MutableRefObject<number>,
  type: WritableIdentifierType = 'TALKGROUP',
): EditableAliasIdentifier {
  return {
    id: createEditableIdentifierId(sequenceRef),
    type,
    protocol: getProtocolOptions(type)[0] ?? 'APCO25',
    value: '',
    minValue: '',
    maxValue: '',
    wacn: '',
    system: '',
    esn: '',
    channelName: '',
  }
}

function toEditableIdentifier(
  sequenceRef: MutableRefObject<number>,
  identifier: AliasIdentifierDTO,
): EditableAliasIdentifier {
  const editableType = isWritableIdentifierType(identifier.type) ? identifier.type : 'TALKGROUP'
  const editable = createEditableIdentifier(sequenceRef, editableType)

  return {
    ...editable,
    protocol: identifier.protocol ?? editable.protocol,
    value: identifier.value != null ? String(identifier.value) : '',
    minValue: identifier.minValue != null ? String(identifier.minValue) : '',
    maxValue: identifier.maxValue != null ? String(identifier.maxValue) : '',
    wacn: identifier.wacn != null ? String(identifier.wacn) : '',
    system: identifier.system != null ? String(identifier.system) : '',
    esn: identifier.esn ?? '',
    channelName: identifier.channelName ?? '',
  }
}

function normalizeColorHex(value: string): string {
  const trimmed = value.trim()
  return trimmed.startsWith('#') ? trimmed : `#${trimmed}`
}

function isValidColorHex(value: string): boolean {
  const trimmed = value.trim()
  return trimmed.length > 0 && COLOR_HEX_RE.test(normalizeColorHex(trimmed))
}

function createAliasDraft(
  sequenceRef: MutableRefObject<number>,
  alias: AliasDTO | null,
  selectedList: string | null,
  listNames: string[],
): AliasDraft {
  if (alias) {
    const editableIdentifiers = alias.identifiers
      .filter(isWritableIdentifier)
      .map((identifier) => toEditableIdentifier(sequenceRef, identifier))
    const unsupportedIdentifiers = alias.identifiers.filter((identifier) => !isWritableIdentifier(identifier))

    return {
      uuid: alias.uuid,
      name: alias.name ?? '',
      aliasListName: alias.aliasListName ?? selectedList ?? listNames[0] ?? '',
      group: alias.group ?? '',
      colorHex: alias.colorHex ?? '',
      iconName: alias.iconName ?? '',
      identifiers: editableIdentifiers,
      unsupportedIdentifiers,
      priority: alias.priority,
      recordable: alias.recordable,
      actions: (alias.actions ?? []).map((action) => toEditableAction(action)),
    }
  }

  return {
    uuid: null,
    name: '',
    aliasListName: selectedList ?? listNames[0] ?? '',
    group: '',
    colorHex: '',
    iconName: '',
    identifiers: [],
    unsupportedIdentifiers: [],
    priority: 100,
    recordable: true,
    actions: [],
  }
}

function matchesSearch(alias: AliasDTO, searchTerm: string): boolean {
  const query = searchTerm.trim().toLowerCase()

  if (!query) {
    return true
  }

  const haystacks = [
    alias.name,
    alias.group,
    alias.aliasListName,
    ...alias.identifiers.map(formatIdentifier),
    ...alias.actions.map(formatAction),
  ]

  return haystacks.some((value) => value?.toLowerCase().includes(query))
}

function parseIntegerField(value: string, label: string): { value?: number; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return { error: `${label} is required.` }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (!Number.isInteger(parsed)) {
    return { error: `${label} must be an integer.` }
  }

  if (!Number.isSafeInteger(parsed)) {
    return { error: `${label} is out of safe integer range.` }
  }

  if (parsed < -2147483648 || parsed > 2147483647) {
    return { error: `${label} must be between -2147483648 and 2147483647.` }
  }

  return { value: parsed }
}

function createIdentifierDTO(fields: {
  type: WritableIdentifierType
  protocol?: string | null
  value?: number | null
  minValue?: number | null
  maxValue?: number | null
  wacn?: number | null
  system?: number | null
  esn?: string | null
  channelName?: string | null
}): AliasIdentifierDTO {
  return {
    type: fields.type,
    protocol: fields.protocol ?? null,
    value: fields.value ?? null,
    minValue: fields.minValue ?? null,
    maxValue: fields.maxValue ?? null,
    wacn: fields.wacn ?? null,
    system: fields.system ?? null,
    status: null,
    channelName: fields.channelName ?? null,
    priority: null,
    esn: fields.esn ?? null,
    dcsCode: null,
    loJackId: null,
    loJackFunction: null,
    displayValue: null,
  }
}

function buildRangeIdentifierDTO(
  identifier: EditableAliasIdentifier,
  label: string,
): { dto?: AliasIdentifierDTO; error?: string } {
  const minValue = parseIntegerField(identifier.minValue, `${label} min value`)
  if (minValue.error) return { error: minValue.error }
  const maxValue = parseIntegerField(identifier.maxValue, `${label} max value`)
  if (maxValue.error) return { error: maxValue.error }
  const min = minValue.value
  const max = maxValue.value
  if (min == null || max == null) {
    return { error: `${label} min and max values are required.` }
  }
  if (min > max) {
    return { error: `${label} must have min value less than or equal to max value.` }
  }
  return {
    dto: createIdentifierDTO({
      type: identifier.type,
      protocol: identifier.protocol,
      minValue: min,
      maxValue: max,
    }),
  }
}

function buildIdentifierDTO(identifier: EditableAliasIdentifier, index: number): { dto?: AliasIdentifierDTO; error?: string } {
  const label = `Identifier ${index + 1}`

  switch (identifier.type) {
    case 'TALKGROUP': {
      const value = parseIntegerField(identifier.value, `${label} value`)
      if (value.error) return { error: value.error }
      return { dto: createIdentifierDTO({ type: identifier.type, protocol: identifier.protocol, value: value.value ?? null }) }
    }
    case 'TALKGROUP_RANGE': {
      return buildRangeIdentifierDTO(identifier, label)
    }
    case 'RADIO_ID': {
      const value = parseIntegerField(identifier.value, `${label} value`)
      if (value.error) return { error: value.error }
      return { dto: createIdentifierDTO({ type: identifier.type, protocol: identifier.protocol, value: value.value ?? null }) }
    }
    case 'RADIO_ID_RANGE': {
      return buildRangeIdentifierDTO(identifier, label)
    }
    case 'P25_FULLY_QUALIFIED_TALKGROUP':
    case 'P25_FULLY_QUALIFIED_RADIO_ID': {
      const wacn = parseIntegerField(identifier.wacn, `${label} WACN`)
      if (wacn.error) return { error: wacn.error }
      const system = parseIntegerField(identifier.system, `${label} system`)
      if (system.error) return { error: system.error }
      const value = parseIntegerField(identifier.value, `${label} value`)
      if (value.error) return { error: value.error }
      return {
        dto: createIdentifierDTO({
          type: identifier.type,
          value: value.value ?? null,
          wacn: wacn.value ?? null,
          system: system.value ?? null,
        }),
      }
    }
    case 'ESN': {
      const esn = identifier.esn.trim()
      if (!esn) {
        return { error: `${label} ESN is required.` }
      }
      return { dto: createIdentifierDTO({ type: identifier.type, esn }) }
    }
    case 'BROADCAST_CHANNEL': {
      const channelName = identifier.channelName.trim()
      if (!channelName) {
        return { error: `${label} channel name is required.` }
      }
      return { dto: createIdentifierDTO({ type: identifier.type, channelName }) }
    }
  }
}

function buildAliasRequest(draft: AliasDraft, existingAlias: AliasDTO | null): { request?: AliasRequest; error?: string } {
  const name = draft.name.trim()
  if (!name) {
    return { error: 'Alias name is required.' }
  }

  const aliasListName = draft.aliasListName.trim()
  if (!aliasListName) {
    return { error: 'Alias list name is required.' }
  }

  const colorHex = draft.colorHex.trim()
  if (colorHex && !isValidColorHex(colorHex)) {
    return { error: 'Color must be a 3-, 6-, or 8-digit hex value.' }
  }

  if (!colorHex && existingAlias?.colorHex) {
    return { error: 'Clearing an alias color is not supported by the current API yet.' }
  }

  if (draft.priority !== -1 && (draft.priority < 1 || draft.priority > 100)) {
    return { error: 'Priority must be Default (100), Do Not Monitor (-1), or a value from 1 to 99.' }
  }

  const request: AliasRequest = {
    name,
    aliasListName,
    group: draft.group.trim(),
    colorHex: colorHex ? normalizeColorHex(colorHex) : undefined,
    iconName: draft.iconName.trim(),
    recordable: draft.recordable,
    priority: draft.priority,
  }

  const identifiers: AliasIdentifierDTO[] = []
  for (const [index, identifier] of draft.identifiers.entries()) {
    const result = buildIdentifierDTO(identifier, index)
    if (result.error) {
      return { error: result.error }
    }
    identifiers.push(result.dto as AliasIdentifierDTO)
  }
  request.identifiers = identifiers

  const actions: AliasActionDTO[] = []
  for (const [index, action] of draft.actions.entries()) {
    const label = `Action ${index + 1}`

    if (!isWritableActionType(action.type)) {
      return { error: `${label} has an unsupported type.` }
    }

    if (action.type === 'BEEP') {
      actions.push({ type: action.type, path: null, script: null })
      continue
    }

    if (action.type === 'CLIP') {
      const path = action.path?.trim() ?? ''
      if (!path) {
        return { error: `${label} clip path is required.` }
      }
      actions.push({ type: action.type, path, script: null })
      continue
    }

    const script = action.script?.trim() ?? ''
    if (!script) {
      return { error: `${label} script path is required.` }
    }
    actions.push({ type: action.type, path: null, script })
  }
  request.actions = actions

  return { request }
}

export function AliasList() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const { listName } = useParams<{ listName?: string }>()
  const [searchParams, setSearchParams] = useSearchParams()
  const selectedList = listName ?? null
  const viewMode = (searchParams.get('view') ?? 'alias') as 'alias' | 'identifier' | 'record'
  const [idTypeFilter, setIdTypeFilter] = useState<string>('all')
  const [searchTerm, setSearchTerm] = useState('')
  const [selectedAliasKey, setSelectedAliasKey] = useState<string | null>(null)
  const [draft, setDraft] = useState<AliasDraft | null>(null)
  const [mutationError, setMutationError] = useState<string | null>(null)
  const [navigationConfirmOpen, setNavigationConfirmOpen] = useState(false)
  const [deleteConfirm, setDeleteConfirm] = useState<{ uuid: string; name: string; trigger: HTMLButtonElement | null } | null>(null)
  const [listDeleteConfirm, setListDeleteConfirm] = useState<{ name: string; trigger: HTMLButtonElement | null } | null>(null)
  const [listRenameTarget, setListRenameTarget] = useState<string | null>(null)
  const [listRenameValue, setListRenameValue] = useState('')
  const [listCreateOpen, setListCreateOpen] = useState(false)
  const [listCreateValue, setListCreateValue] = useState('')
  const [listMutationError, setListMutationError] = useState<string | null>(null)
  const editableIdentifierSequenceRef = useRef(0)
  const savedDraftRef = useRef<AliasDraft | null>(null)
  const isDirtyRef = useRef(false)

  const { data: listNames = [], isLoading: listsLoading } = useQuery({
    queryKey: ['aliases', 'lists'],
    queryFn: aliasesApi.getLists,
    refetchInterval: 30_000,
  })

  const { data: aliases = [], isLoading: aliasesLoading } = useQuery({
    queryKey: ['aliases', selectedList ?? '__all__'],
    queryFn: selectedList ? () => aliasesApi.getByList(selectedList) : aliasesApi.getAll,
    staleTime: 30_000,
    refetchInterval: 30_000,
  })

  const { data: icons = [], isLoading: iconsLoading } = useQuery({
    queryKey: ['icons'],
    queryFn: iconsApi.getAll,
    staleTime: 300_000,
    refetchInterval: 300_000,
  })

  const filteredAliases = useMemo(
    () => aliases.filter((alias) => matchesSearch(alias, searchTerm)),
    [aliases, searchTerm],
  )

  const flatIdentifiers = useMemo(
    () => filteredAliases.flatMap(alias =>
      (alias.identifiers ?? []).map(id => ({
        identifier: id,
        aliasName: alias.name ?? '',
        aliasGroup: alias.group ?? '',
        aliasKey: getAliasRowKey(alias),
        alias,
      }))
    ).filter(row => idTypeFilter === 'all' || row.identifier.type === idTypeFilter),
    [filteredAliases, idTypeFilter],
  )

  const identifierTypes = useMemo(
    () => Array.from(new Set(filteredAliases.flatMap(a => (a.identifiers ?? []).map(id => id.type ?? '')))).filter(Boolean).sort(),
    [filteredAliases],
  )

  const recordableAliases = useMemo(
    () => ({ yes: filteredAliases.filter(a => a.recordable === true), no: filteredAliases.filter(a => !a.recordable) }),
    [filteredAliases],
  )

  const iconNames = useMemo(() => {
    const names = new Set(icons.map((icon) => icon.name))
    const selectedIconName = draft?.iconName.trim()

    if (selectedIconName) {
      names.add(selectedIconName)
    }

    return Array.from(names).sort((left, right) => left.localeCompare(right))
  }, [draft?.iconName, icons])

  const draftStreamable = draft ? isDraftStreamable(draft) : false

  const selectedAlias = useMemo(() => {
    if (!selectedAliasKey || selectedAliasKey === NEW_ALIAS_KEY) {
      return null
    }

    return aliases.find((alias) => getAliasRowKey(alias) === selectedAliasKey) ?? null
  }, [aliases, selectedAliasKey])

  useEffect(() => {
    savedDraftRef.current = null
    setSelectedAliasKey(null)
    setDraft(null)
    setDeleteConfirm(null)
    setMutationError(null)
  }, [selectedList])

  useEffect(() => {
    if (selectedAliasKey && selectedAliasKey !== NEW_ALIAS_KEY && !selectedAlias) {
      savedDraftRef.current = null
      setSelectedAliasKey(null)
      setDraft(null)
    }
  }, [selectedAlias, selectedAliasKey])

  const createMutation = useMutation({
    mutationFn: (request: AliasRequest) => aliasesApi.create(request),
    onMutate: () => setMutationError(null),
    onSuccess: (createdAlias) => {
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      if (selectedList && createdAlias.aliasListName && createdAlias.aliasListName !== selectedList) {
        isDirtyRef.current = false
        void navigate(`/aliases/${encodeURIComponent(createdAlias.aliasListName)}`)
      }
      const newDraft = createAliasDraft(editableIdentifierSequenceRef, createdAlias, createdAlias.aliasListName, listNames)
      savedDraftRef.current = newDraft
      setSelectedAliasKey(getAliasRowKey(createdAlias))
      setDraft(newDraft)
    },
    onError: (error: unknown) => {
      setMutationError(getApiErrorMessage(error, 'Failed to create alias.'))
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ uuid, request }: { uuid: string; request: AliasRequest }) => aliasesApi.update(uuid, request),
    onMutate: () => setMutationError(null),
    onSuccess: (updatedAlias) => {
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      if (selectedList && updatedAlias.aliasListName && updatedAlias.aliasListName !== selectedList) {
        isDirtyRef.current = false
        void navigate(`/aliases/${encodeURIComponent(updatedAlias.aliasListName)}`)
      }
      const newDraft = createAliasDraft(editableIdentifierSequenceRef, updatedAlias, updatedAlias.aliasListName, listNames)
      savedDraftRef.current = newDraft
      setSelectedAliasKey(getAliasRowKey(updatedAlias))
      setDraft(newDraft)
    },
    onError: (error: unknown) => {
      setMutationError(getApiErrorMessage(error, 'Failed to update alias.'))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (uuid: string) => aliasesApi.delete(uuid),
    onMutate: () => setMutationError(null),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      setDeleteConfirm(null)
      savedDraftRef.current = null
      setSelectedAliasKey(null)
      setDraft(null)
    },
    onError: (error: unknown) => {
      setMutationError(getApiErrorMessage(error, 'Failed to delete alias.'))
    },
  })

  const createListMutation = useMutation({
    mutationFn: (name: string) => aliasesApi.createList(name),
    onMutate: () => setListMutationError(null),
    onSuccess: (_data, name) => {
      void queryClient.invalidateQueries({ queryKey: ['aliases', 'lists'] })
      setListCreateOpen(false)
      setListCreateValue('')
      void navigate(`/aliases/${encodeURIComponent(name)}`)
    },
    onError: (error: unknown) => {
      setListMutationError(getApiErrorMessage(error, 'Failed to create alias list.'))
    },
  })

  const renameListMutation = useMutation({
    mutationFn: ({ oldName, newName }: { oldName: string; newName: string }) =>
      aliasesApi.renameList(oldName, newName),
    onMutate: () => setListMutationError(null),
    onSuccess: (_data, { oldName, newName }) => {
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      setListRenameTarget(null)
      setListRenameValue('')
      if (selectedList === oldName) {
        void navigate(`/aliases/${encodeURIComponent(newName)}`)
      }
    },
    onError: (error: unknown) => {
      setListMutationError(getApiErrorMessage(error, 'Failed to rename alias list.'))
    },
  })

  const deleteListMutation = useMutation({
    mutationFn: (name: string) => aliasesApi.deleteList(name),
    onMutate: () => setListMutationError(null),
    onSuccess: (_data, name) => {
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      setListDeleteConfirm(null)
      if (selectedList === name) {
        void navigate('/aliases')
      }
    },
    onError: (error: unknown) => {
      setListMutationError(getApiErrorMessage(error, 'Failed to delete alias list.'))
    },
  })

  function selectAlias(alias: AliasDTO) {
    const d = createAliasDraft(editableIdentifierSequenceRef, alias, selectedList, listNames)
    savedDraftRef.current = d
    setSelectedAliasKey(getAliasRowKey(alias))
    setDraft(d)
    setMutationError(null)
  }

  function startCreateAlias() {
    const d = createAliasDraft(editableIdentifierSequenceRef, null, selectedList, listNames)
    savedDraftRef.current = d
    setSelectedAliasKey(NEW_ALIAS_KEY)
    setDraft(d)
    setMutationError(null)
  }

  function cloneAlias() {
    if (!draft) return
    const cloned: AliasDraft = {
      ...draft,
      uuid: null,
      name: draft.name ? `${draft.name} (Copy)` : '',
      identifiers: draft.identifiers.map(id => ({
        ...id,
        id: createEditableIdentifierId(editableIdentifierSequenceRef),
      })),
    }
    savedDraftRef.current = cloned
    setSelectedAliasKey(NEW_ALIAS_KEY)
    setDraft(cloned)
    setMutationError(null)
  }

  function moveToList(targetList: string) {
    if (!draft || !draft.uuid || draft.aliasListName === targetList) return
    const moved = { ...draft, aliasListName: targetList }
    setDraft(moved)

    const existingAlias = selectedAlias
    const result = buildAliasRequest(moved, existingAlias ?? null)
    if (result.error) {
      setMutationError(result.error)
      return
    }

    updateMutation.mutate({ uuid: draft.uuid, request: result.request as AliasRequest })
  }

  function resetDraft() {
    if (selectedAliasKey === NEW_ALIAS_KEY) {
      const d = createAliasDraft(editableIdentifierSequenceRef, null, selectedList, listNames)
      savedDraftRef.current = d
      setDraft(d)
      setMutationError(null)
      return
    }

    if (selectedAlias) {
      const d = createAliasDraft(editableIdentifierSequenceRef, selectedAlias, selectedList, listNames)
      savedDraftRef.current = d
      setDraft(d)
      setMutationError(null)
    }
  }

  function handleSave() {
    if (!draft) {
      return
    }

    const existingAlias = selectedAliasKey && selectedAliasKey !== NEW_ALIAS_KEY ? selectedAlias : null
    const result = buildAliasRequest(draft, existingAlias)

    if (result.error) {
      setMutationError(result.error)
      return
    }

    if (selectedAliasKey === NEW_ALIAS_KEY) {
      createMutation.mutate(result.request as AliasRequest)
      return
    }

    if (!draft.uuid) {
      setMutationError('This alias cannot be updated from the web console until it has a UUID.')
      return
    }

    updateMutation.mutate({ uuid: draft.uuid, request: result.request as AliasRequest })
  }

  function openDeleteModal(trigger: HTMLButtonElement | null) {
    if (!draft?.uuid) {
      setMutationError('This alias cannot be deleted from the web console until it has a UUID.')
      return
    }

    setDeleteConfirm({ uuid: draft.uuid, name: draft.name, trigger })
  }

  function closeDeleteModal() {
    setDeleteConfirm(null)
  }

  const mutationPending = createMutation.isPending || updateMutation.isPending || deleteMutation.isPending

  // Dirty detection for unsaved alias changes.
  const isDirty = draft !== null && !deepEqual(draft, savedDraftRef.current)
  useEffect(() => {
    isDirtyRef.current = isDirty
  }, [isDirty])
  const isDirtyPredicate = useCallback(() => isDirtyRef.current, [])
  const blocker = useBlocker(isDirtyPredicate)

  useEffect(() => {
    if (blocker.state === 'blocked') {
      setNavigationConfirmOpen(true)
      return
    }

    setNavigationConfirmOpen(false)
  }, [blocker.state])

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
    <>
      <PlaylistEditorTabs />
      <div className="flex gap-4 h-full min-h-0">
      {/* Sidebar – alias list names */}
      <aside className="w-52 shrink-0 space-y-1">
        <div className="flex items-center justify-between px-2 mb-2">
          <p className="text-xs uppercase tracking-wider text-gray-500">Alias Lists</p>
          <button
            onClick={() => { setListCreateOpen(true); setListCreateValue(''); setListMutationError(null) }}
            title="New alias list"
            className="text-xs text-blue-400 hover:text-blue-300 transition-colors"
          >
            + New
          </button>
        </div>

        {/* New list inline form */}
        {listCreateOpen && (
          <div className="px-2 pb-2 space-y-1">
            <input
              autoFocus
              value={listCreateValue}
              onChange={e => setListCreateValue(e.target.value)}
              onKeyDown={e => {
                if (e.key === 'Enter' && listCreateValue.trim()) {
                  createListMutation.mutate(listCreateValue.trim())
                } else if (e.key === 'Escape') {
                  setListCreateOpen(false)
                }
              }}
              placeholder="List name…"
              className="w-full rounded border border-gray-700 bg-gray-900 px-2 py-1 text-xs text-white"
            />
            <div className="flex gap-1">
              <button
                disabled={!listCreateValue.trim() || createListMutation.isPending}
                onClick={() => createListMutation.mutate(listCreateValue.trim())}
                className="flex-1 rounded bg-blue-700 px-2 py-1 text-xs text-white hover:bg-blue-600 disabled:opacity-50"
              >
                Create
              </button>
              <button
                onClick={() => { setListCreateOpen(false); setListMutationError(null) }}
                className="rounded border border-gray-700 px-2 py-1 text-xs text-gray-400 hover:text-white"
              >
                Cancel
              </button>
            </div>
            {listMutationError && (
              <p className="text-xs text-red-400">{listMutationError}</p>
            )}
          </div>
        )}

        <button
          onClick={() => navigate('/aliases')}
          className={`w-full text-left px-3 py-2 rounded text-sm transition-colors ${
            selectedList === null
              ? 'bg-blue-700 text-white'
              : 'text-gray-300 hover:bg-gray-800'
          }`}
        >
          All Aliases
        </button>
        {listsLoading && <p className="text-xs text-gray-500 px-3">Loading…</p>}
        {listNames.map(name => (
          <div key={name} className="group relative">
            {listRenameTarget === name ? (
              <div className="px-2 py-1 space-y-1">
                <input
                  autoFocus
                  value={listRenameValue}
                  onChange={e => setListRenameValue(e.target.value)}
                  onKeyDown={e => {
                    if (e.key === 'Enter' && listRenameValue.trim() && listRenameValue.trim() !== name) {
                      renameListMutation.mutate({ oldName: name, newName: listRenameValue.trim() })
                    } else if (e.key === 'Escape') {
                      setListRenameTarget(null)
                    }
                  }}
                  className="w-full rounded border border-gray-700 bg-gray-900 px-2 py-1 text-xs text-white"
                />
                <div className="flex gap-1">
                  <button
                    disabled={!listRenameValue.trim() || listRenameValue.trim() === name || renameListMutation.isPending}
                    onClick={() => renameListMutation.mutate({ oldName: name, newName: listRenameValue.trim() })}
                    className="flex-1 rounded bg-blue-700 px-2 py-1 text-xs text-white hover:bg-blue-600 disabled:opacity-50"
                  >
                    Rename
                  </button>
                  <button
                    onClick={() => { setListRenameTarget(null); setListMutationError(null) }}
                    className="rounded border border-gray-700 px-2 py-1 text-xs text-gray-400 hover:text-white"
                  >
                    Cancel
                  </button>
                </div>
                {listMutationError && listRenameTarget === name && (
                  <p className="text-xs text-red-400">{listMutationError}</p>
                )}
              </div>
            ) : (
              <button
                onClick={() => navigate(`/aliases/${encodeURIComponent(name)}`)}
                className={`w-full text-left px-3 py-2 rounded text-sm transition-colors ${
                  selectedList === name
                    ? 'bg-blue-700 text-white'
                    : 'text-gray-300 hover:bg-gray-800'
                }`}
              >
                {name}
              </button>
            )}
            {/* Per-list actions (shown on hover) */}
            {listRenameTarget !== name && (
              <div className="absolute right-1 top-1/2 -translate-y-1/2 hidden group-hover:flex gap-0.5">
                <button
                  title="Rename list"
                  onClick={e => {
                    e.stopPropagation()
                    setListRenameTarget(name)
                    setListRenameValue(name)
                    setListMutationError(null)
                  }}
                  className="rounded px-1 py-0.5 text-xs text-gray-400 hover:bg-gray-700 hover:text-white"
                >
                  ✎
                </button>
                <button
                  title="Delete list and all its aliases"
                  onClick={e => {
                    e.stopPropagation()
                    setListDeleteConfirm({ name, trigger: e.currentTarget })
                  }}
                  className="rounded px-1 py-0.5 text-xs text-red-400 hover:bg-gray-700 hover:text-red-300"
                >
                  ✕
                </button>
              </div>
            )}
          </div>
        ))}
      </aside>

      {/* Main table */}
      <div className="flex-1 min-w-0 space-y-4 min-h-0">
        <div className="flex flex-col gap-3 xl:flex-row xl:items-end xl:justify-between">
          <div>
            <h1 className="text-xl font-bold text-white">{selectedList ?? 'All Aliases'}</h1>
            <p className="mt-1 text-sm text-gray-500">
              Create, edit, and curate aliases from the web console instead of treating them as a read-only report.
            </p>
          </div>
          <div className="flex flex-wrap gap-2 xl:justify-end">
            <input
              value={searchTerm}
              onChange={(event) => setSearchTerm(event.target.value)}
              placeholder="Search aliases, identifiers, actions…"
              className="min-w-72 rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
            />
            <button
              onClick={startCreateAlias}
              className="rounded bg-blue-700 px-3 py-2 text-sm text-white hover:bg-blue-600 transition-colors"
            >
              + New Alias
            </button>
          </div>
        </div>

        {/* View By tabs */}
        <div className="flex items-center gap-1 border-b border-gray-800 pb-0">
          <span className="text-xs text-gray-500 mr-2">View By:</span>
          {([['alias', 'Alias'], ['identifier', 'Identifier'], ['record', 'Record']] as const).map(([mode, label]) => (
            <button
              key={mode}
              onClick={() => setSearchParams(mode === 'alias' ? {} : { view: mode })}
              className={`px-3 py-1.5 text-sm rounded-t border-b-2 transition-colors ${
                viewMode === mode
                  ? 'border-blue-500 text-white'
                  : 'border-transparent text-gray-400 hover:text-white hover:border-gray-600'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {viewMode === 'identifier' && (
          <div className="space-y-3">
            <div className="flex items-center gap-3">
              <span className="text-sm text-gray-400">Type:</span>
              <select
                value={idTypeFilter}
                onChange={e => setIdTypeFilter(e.target.value)}
                className="bg-gray-800 border border-gray-700 rounded px-2 py-1 text-sm text-white"
              >
                <option value="all">All Types</option>
                {identifierTypes.map(t => <option key={t} value={t}>{t}</option>)}
              </select>
              <span className="text-xs text-gray-500">{flatIdentifiers.length} identifiers</span>
            </div>
            <div className="overflow-x-auto rounded-lg border border-gray-800">
              <table className="w-full text-sm">
                <thead className="bg-gray-900 text-gray-400 uppercase text-xs tracking-wide">
                  <tr>
                    <th className="px-4 py-3 text-left">Identifier</th>
                    <th className="px-4 py-3 text-left">Type</th>
                    <th className="px-4 py-3 text-left">Alias</th>
                    <th className="px-4 py-3 text-left">Group</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-800">
                  {flatIdentifiers.map((row, i) => (
                    <tr
                      key={`${row.aliasKey}::${row.identifier.type ?? ''}::${formatIdentifier(row.identifier)}::${i}`}
                      className="bg-gray-950 hover:bg-gray-900 cursor-pointer transition-colors"
                      onClick={() => { selectAlias(row.alias) }}
                    >
                      <td className="px-4 py-3 text-white font-mono text-xs">{formatIdentifier(row.identifier)}</td>
                      <td className="px-4 py-3 text-gray-400 text-xs">{row.identifier.type ?? '—'}</td>
                      <td className="px-4 py-3 text-gray-300">{row.aliasName || '—'}</td>
                      <td className="px-4 py-3 text-gray-400">{row.aliasGroup || '—'}</td>
                    </tr>
                  ))}
                  {flatIdentifiers.length === 0 && (
                    <tr>
                      <td colSpan={4} className="px-4 py-8 text-center text-gray-500">No identifiers match</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {viewMode === 'record' && (
          <div className="grid grid-cols-2 gap-4">
            {([false, true] as const).map(isRecord => {
              const items = isRecord ? recordableAliases.yes : recordableAliases.no
              return (
              <div key={String(isRecord)} className="rounded-lg border border-gray-800 overflow-hidden">
                <div className="bg-gray-900 border-b border-gray-800 px-4 py-3 flex items-center justify-between">
                  <span className="text-sm font-medium text-white">
                    {isRecord ? 'Record Audio' : "Don't Record Audio"}
                  </span>
                  <span className="text-xs text-gray-400">
                    {items.length}
                  </span>
                </div>
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead className="bg-gray-900 text-gray-400 uppercase text-xs tracking-wide">
                      <tr>
                        <th className="px-4 py-2 text-left">Alias</th>
                        <th className="px-4 py-2 text-left">Group</th>
                        <th className="w-16"></th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-gray-800 bg-gray-950">
                      {items.map(alias => (
                        <tr
                          key={getAliasRowKey(alias)}
                          className="hover:bg-gray-900 transition-colors group"
                        >
                          <td className="px-4 py-2 text-gray-200 truncate">{alias.name || '—'}</td>
                          <td className="px-4 py-2 text-gray-400 truncate">{alias.group || '—'}</td>
                          <td className="px-4 py-2 text-right">
                            <button
                              title="Open in Alias editor"
                              onClick={() => {
                                selectAlias(alias)
                                setSearchParams({})
                              }}
                              className="opacity-0 group-hover:opacity-100 transition-opacity text-xs px-2 py-1 rounded bg-gray-800 hover:bg-gray-700 text-gray-300 shrink-0"
                            >
                              Edit →
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                  {items.length === 0 && (
                    <p className="px-4 py-6 text-sm text-gray-500 text-center">
                      {isRecord ? 'No recordable aliases available' : 'None'}
                    </p>
                  )}
                </div>
              </div>
              )
            })}
          </div>
        )}

        {viewMode === 'alias' && (
        <div className="grid gap-4 min-h-0 xl:grid-cols-[minmax(0,1.2fr)_minmax(360px,0.8fr)]">
          <section className="min-w-0 overflow-hidden rounded-lg border border-gray-800 bg-gray-950">
            <div className="flex items-center justify-between border-b border-gray-800 bg-gray-900 px-4 py-3">
              <span className="text-sm font-medium text-white">Aliases</span>
              <span className="text-xs text-gray-400">{filteredAliases.length} shown</span>
            </div>
            {aliasesLoading ? (
              <p className="p-4 text-gray-400">Loading…</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-gray-900 text-gray-400 uppercase text-xs tracking-wide">
                    <tr>
                      <th className="w-8 px-2 py-3"></th>
                      <th className="px-4 py-3 text-left">Name</th>
                      <th className="px-4 py-3 text-left">Group</th>
                      <th className="px-4 py-3 text-left">List</th>
                      <th className="px-4 py-3 text-left">Identifiers</th>
                      <th className="px-4 py-3 text-left">Flags</th>
                      <th className="px-4 py-3 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-800">
                    {filteredAliases.map((alias) => (
                      <AliasRow
                        key={getAliasRowKey(alias)}
                        alias={alias}
                        selected={getAliasRowKey(alias) === selectedAliasKey}
                        onClick={() => selectAlias(alias)}
                        onDelete={(trigger) => {
                          selectAlias(alias)
                          if (alias.uuid) {
                            setDeleteConfirm({ uuid: alias.uuid, name: alias.name ?? '', trigger })
                          }
                        }}
                      />
                    ))}
                    {filteredAliases.length === 0 && (
                      <tr>
                        <td colSpan={7} className="px-4 py-8 text-center text-gray-500">
                          No aliases match the current filter.
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className="min-w-0 rounded-lg border border-gray-800 bg-gray-900 p-4 space-y-4">
            {!draft ? (
              <div className="flex h-full min-h-96 items-center justify-center rounded-lg border border-dashed border-gray-800 bg-gray-950 text-center text-sm text-gray-500">
                Select an alias to edit it, or create a new alias.
              </div>
            ) : (
              <>
                <div className="flex items-start justify-between gap-4">
                  <div>
                    <h2 className="text-lg font-semibold text-white">
                      {selectedAliasKey === NEW_ALIAS_KEY ? 'New Alias' : draft.name || 'Edit Alias'}
                    </h2>
                    <p className="mt-1 text-sm text-gray-500">
                      Metadata edits are always supported. Identifier editing supports talkgroups, radio IDs, P25 fully-qualified IDs, ESNs, and broadcast channels. Other identifier types (DCS, LoJack, Unit Status, etc.) are shown read-only and are preserved on save.
                    </p>
                  </div>
                  <span className="rounded-full bg-gray-800 px-2 py-1 text-xs text-gray-300">
                    {selectedAliasKey === NEW_ALIAS_KEY ? 'Creating' : 'Editing'}
                  </span>
                </div>

                {mutationError && <p className="text-sm text-red-400">{mutationError}</p>}

                <div className="grid gap-3 md:grid-cols-2">
                  <Field label="Alias Name *">
                    <input
                      value={draft.name}
                      onChange={(event) => setDraft((current) => current ? { ...current, name: event.target.value } : current)}
                      className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                    />
                  </Field>

                  <Field label="Alias List *">
                    <>
                      <input
                        list="alias-list-options"
                        value={draft.aliasListName}
                        onChange={(event) => setDraft((current) => current ? { ...current, aliasListName: event.target.value } : current)}
                        className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                      />
                      <datalist id="alias-list-options">
                        {listNames.map((name) => (
                          <option key={name} value={name} />
                        ))}
                      </datalist>
                    </>
                  </Field>

                  <Field label="Group">
                    <input
                      value={draft.group}
                      onChange={(event) => setDraft((current) => current ? { ...current, group: event.target.value } : current)}
                      className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                    />
                  </Field>

                  <Field label="Color Hex">
                    <div className="flex items-center gap-3">
                      <input
                        value={draft.colorHex}
                        onChange={(event) => setDraft((current) => current ? { ...current, colorHex: event.target.value } : current)}
                        placeholder="#38bdf8"
                        className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                      />
                      <span
                        className="h-8 w-8 rounded border border-gray-700"
                        style={{ backgroundColor: draft.colorHex && isValidColorHex(draft.colorHex) ? normalizeColorHex(draft.colorHex) : 'transparent' }}
                      />
                    </div>
                  </Field>

                  <Field label="Icon">
                    <div className="space-y-2">
                      <select
                        value={draft.iconName}
                        onChange={(event) => setDraft((current) => current ? { ...current, iconName: event.target.value } : current)}
                        className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                      >
                        <option value="">No icon</option>
                        {iconNames.map((iconName) => (
                          <option key={iconName} value={iconName}>{iconName}</option>
                        ))}
                      </select>
                      {iconsLoading && (
                        <p className="text-xs text-gray-500">Loading icon catalog…</p>
                      )}
                    </div>
                  </Field>
                </div>

                <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-4">
                  <Field label="Playback Priority">
                    <select
                      value={draft.priority}
                      onChange={(event) => setDraft((current) => current ? { ...current, priority: Number.parseInt(event.target.value, 10) } : current)}
                      className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                    >
                      {PRIORITY_OPTIONS.map((option) => (
                        <option key={option.value} value={option.value}>{option.label}</option>
                      ))}
                    </select>
                  </Field>

                  <div className="rounded-lg border border-gray-800 bg-gray-950 px-3 py-3">
                    <label className="flex items-start gap-3 text-sm text-white">
                      <input
                        type="checkbox"
                        checked={draft.recordable}
                        onChange={(event) => setDraft((current) => current ? { ...current, recordable: event.target.checked } : current)}
                        className="mt-0.5 h-4 w-4 rounded border-gray-600 bg-gray-900 text-blue-500"
                      />
                      <span>
                        <span className="block font-medium">Record audio</span>
                        <span className="mt-1 block text-xs text-gray-500">Adds or removes the Record identifier for this alias.</span>
                      </span>
                    </label>
                  </div>

                  <SummaryCard label="Streamable" value={draftStreamable ? 'Yes' : 'No'} description="Derived from Broadcast Channel identifiers." />
                  <SummaryCard label="Actions" value={draft.actions.length > 0 ? `${draft.actions.length}` : 'None'} description="Server-side actions that run when this alias matches." />
                </div>

                <div className="space-y-3 rounded-lg border border-gray-800 bg-gray-950 p-4">
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <h3 className="text-sm font-semibold text-white">Actions</h3>
                      <p className="text-xs text-gray-500">
                        Configure local server actions triggered when this alias matches.
                      </p>
                    </div>
                    <button
                      onClick={() => setDraft((current) => current
                        ? {
                            ...current,
                            actions: [...current.actions, createEditableAction()],
                          }
                        : current)}
                      className="rounded bg-gray-800 px-3 py-1.5 text-sm text-white hover:bg-gray-700 transition-colors"
                    >
                      + Add Action
                    </button>
                  </div>

                  {draft.actions.length === 0 ? (
                    <p className="text-sm text-gray-500">No actions configured.</p>
                  ) : (
                    <div className="space-y-3">
                      {draft.actions.map((action, index) => (
                        <EditableActionCard
                          key={`${action.type}-${index}`}
                          action={action}
                          index={index}
                          disabled={false}
                          onChange={(nextAction) => setDraft((current) => {
                            if (!current) {
                              return current
                            }

                            return {
                              ...current,
                              actions: current.actions.map((existingAction, existingIndex) => (
                                existingIndex === index ? nextAction : existingAction
                              )),
                            }
                          })}
                          onRemove={() => setDraft((current) => {
                            if (!current) {
                              return current
                            }

                            return {
                              ...current,
                              actions: current.actions.filter((_, existingIndex) => existingIndex !== index),
                            }
                          })}
                        />
                      ))}
                    </div>
                  )}
                </div>

                <div className="space-y-3 rounded-lg border border-gray-800 bg-gray-950 p-4">
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <h3 className="text-sm font-semibold text-white">Identifiers</h3>
                      <p className="text-xs text-gray-500">
                        Edit supported identifier types directly. Unsupported legacy identifier types are preserved but remain read-only.
                      </p>
                    </div>
                    <button
                      onClick={() => setDraft((current) => current
                        ? {
                            ...current,
                            identifiers: [...current.identifiers, createEditableIdentifier(editableIdentifierSequenceRef)],
                          }
                        : current)}
                      className="rounded bg-gray-800 px-3 py-1.5 text-sm text-white hover:bg-gray-700 transition-colors"
                    >
                      + Add Identifier
                    </button>
                  </div>

                  {draft.unsupportedIdentifiers.length > 0 && (
                    <div className="rounded border border-amber-900 bg-amber-950/40 p-3 text-sm text-amber-200">
                      This alias includes read-only identifier types (e.g. DCS, LoJack, Unit Status). They are preserved automatically and shown below.
                    </div>
                  )}

                  {draft.identifiers.length === 0 ? (
                    <p className="text-sm text-gray-500">No editable identifiers configured.</p>
                  ) : (
                    <div className="space-y-3">
                      {draft.identifiers.map((identifier, index) => (
                        <EditableIdentifierCard
                          key={identifier.id}
                          identifier={identifier}
                          index={index}
                          disabled={false}
                          createIdentifier={(type) => createEditableIdentifier(editableIdentifierSequenceRef, type)}
                          onChange={(nextIdentifier) => setDraft((current) => {
                            if (!current) {
                              return current
                            }
                            const identifiers = current.identifiers.map((existingIdentifier) => (
                              existingIdentifier.id === identifier.id ? nextIdentifier : existingIdentifier
                            ))
                            return { ...current, identifiers }
                          })}
                          onRemove={() => setDraft((current) => {
                            if (!current) {
                              return current
                            }
                            return {
                              ...current,
                              identifiers: current.identifiers.filter((existingIdentifier) => existingIdentifier.id !== identifier.id),
                            }
                          })}
                        />
                      ))}
                    </div>
                  )}

                  {draft.unsupportedIdentifiers.length > 0 && (
                    <div className="space-y-2 border-t border-gray-800 pt-3">
                      <p className="text-xs uppercase tracking-wide text-gray-500">Read-Only Unsupported Identifiers</p>
                      <div className="flex flex-wrap gap-1.5">
                        {draft.unsupportedIdentifiers.map((identifier, index) => (
                          <span key={`${identifier.type}-${index}`} className="rounded-full border border-gray-700 px-2 py-1 text-xs text-gray-300">
                            {formatIdentifier(identifier)}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}
                </div>

                {!draft.uuid && selectedAliasKey !== NEW_ALIAS_KEY && (
                  <div className="rounded border border-amber-900 bg-amber-950/40 p-3 text-sm text-amber-200">
                    This alias does not have a UUID yet, so update and delete actions are disabled from the web console.
                  </div>
                )}

                <div className="flex flex-wrap gap-2">
                  <button
                    onClick={handleSave}
                    disabled={mutationPending || (!draft.uuid && selectedAliasKey !== NEW_ALIAS_KEY)}
                    className="rounded bg-blue-700 px-4 py-2 text-sm text-white hover:bg-blue-600 disabled:opacity-50 transition-colors"
                  >
                    {createMutation.isPending || updateMutation.isPending ? 'Saving…' : 'Save Alias'}
                  </button>
                  <button
                    onClick={resetDraft}
                    disabled={mutationPending}
                    className="rounded bg-gray-800 px-4 py-2 text-sm text-white hover:bg-gray-700 disabled:opacity-50 transition-colors"
                  >
                    Reset
                  </button>
                  {selectedAliasKey !== NEW_ALIAS_KEY && (
                    <>
                    <button
                      onClick={cloneAlias}
                      disabled={mutationPending}
                      className="rounded bg-gray-800 px-4 py-2 text-sm text-white hover:bg-gray-700 disabled:opacity-50 transition-colors"
                      title="Create a copy of this alias as a new alias"
                    >
                      Clone
                    </button>
                    <button
                      onClick={(event) => openDeleteModal(event.currentTarget)}
                      disabled={deleteMutation.isPending || !draft.uuid}
                      className="rounded bg-red-900 px-4 py-2 text-sm text-white hover:bg-red-800 disabled:opacity-50 transition-colors"
                    >
                      {deleteMutation.isPending ? 'Deleting…' : 'Delete'}
                    </button>
                    </>
                  )}
                </div>

                {selectedAliasKey !== NEW_ALIAS_KEY && draft.uuid && (
                  <div className="flex items-center gap-2">
                    <span className="text-xs text-gray-500">Move to:</span>
                    <select
                      value=""
                      onChange={(e) => { if (e.target.value) moveToList(e.target.value) }}
                      disabled={mutationPending}
                      className="rounded border border-gray-700 bg-gray-950 px-2 py-1 text-sm text-white disabled:opacity-50"
                    >
                      <option value="">Select list…</option>
                      {listNames.filter(n => n !== draft.aliasListName).map(name => (
                        <option key={name} value={name}>{name}</option>
                      ))}
                    </select>
                  </div>
                )}
              </>
            )}
          </section>
        </div>
        )}
      </div>

      {navigationConfirmOpen && blocker.state === 'blocked' && (
        <ConfirmationModal
          title="Discard unsaved changes?"
          description="You have unsaved alias changes. Leave without saving?"
          confirmLabel="Leave page"
          cancelLabel="Stay"
          onConfirm={confirmBlockedNavigation}
          onCancel={cancelBlockedNavigation}
        />
      )}

      {deleteConfirm && (
        <ConfirmationModal
          title="Delete alias?"
          description={`Delete alias "${deleteConfirm.name}"?`}
          confirmBusy={deleteMutation.isPending}
          errorMessage={deleteMutation.isError ? (mutationError ?? 'Failed to delete alias.') : null}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={() => deleteMutation.mutate(deleteConfirm.uuid)}
          onCancel={closeDeleteModal}
        />
      )}

      {listDeleteConfirm && (
        <ConfirmationModal
          title="Delete alias list?"
          description={selectedList === listDeleteConfirm.name
            ? `Delete list "${listDeleteConfirm.name}" and all ${aliases.length} alias${aliases.length === 1 ? '' : 'es'} in it? This cannot be undone.`
            : `Delete list "${listDeleteConfirm.name}" and all aliases in it? This cannot be undone.`}
          confirmBusy={deleteListMutation.isPending}
          errorMessage={deleteListMutation.isError ? (listMutationError ?? 'Failed to delete alias list.') : null}
          restoreFocusTo={listDeleteConfirm.trigger}
          onConfirm={() => deleteListMutation.mutate(listDeleteConfirm.name)}
          onCancel={() => setListDeleteConfirm(null)}
        />
      )}
    </div>
    </>
  )
}

function AliasRow({
  alias,
  selected,
  onClick,
  onDelete,
}: {
  alias: AliasDTO
  selected: boolean
  onClick: () => void
  onDelete: (trigger: HTMLButtonElement | null) => void
}) {
  const hasColor = alias.colorHex && COLOR_HEX_RE.test(alias.colorHex)
  const identifiers = alias.identifiers ?? []
  const visibleIdentifiers = identifiers.slice(0, 5)
  const identifierBadges = (() => {
    const identifierOccurrences = new Map<string, number>()
    return visibleIdentifiers.map(id => {
      const label = formatIdentifier(id)
      const occurrence = (identifierOccurrences.get(label) ?? 0) + 1
      identifierOccurrences.set(label, occurrence)

      return {
        label,
        key: occurrence === 1 ? label : `${label}:${occurrence}`,
      }
    })
  })()

  return (
    <tr
      className={`cursor-pointer transition-colors ${selected ? 'bg-blue-950/40' : 'bg-gray-950 hover:bg-gray-900'}`}
      onClick={onClick}
    >
      <td className="px-2 py-2 text-center">
        {hasColor ? (
          <span
            className="inline-block h-3 w-3 rounded-full border border-gray-600"
            style={{ backgroundColor: alias.colorHex! }}
            title={alias.colorHex!}
          />
        ) : (
          <span className="inline-block h-3 w-3 rounded-full border border-gray-700 bg-gray-800" title="No color" />
        )}
      </td>
      <td className="px-4 py-2 text-white font-medium">{alias.name || '—'}</td>
      <td className="px-4 py-2 text-gray-400">{alias.group || '—'}</td>
      <td className="px-4 py-2 text-gray-400">{alias.aliasListName || '—'}</td>
      <td className="px-4 py-2 text-gray-400 max-w-xs">
        <div className="flex flex-wrap gap-1">
          {identifierBadges.map(({ label, key }) => (
            <span key={key} className="inline-block bg-gray-800 rounded px-1.5 py-0.5 text-xs text-gray-300">
              {label}
            </span>
          ))}
          {identifiers.length > 5 && (
            <span className="inline-block bg-gray-800 rounded px-1.5 py-0.5 text-xs text-gray-500">
              +{identifiers.length - 5}
            </span>
          )}
        </div>
      </td>
      <td className="px-4 py-2">
        <div className="flex flex-wrap gap-1.5">
          <span className="rounded-full bg-gray-800 px-2 py-1 text-xs text-gray-300">{formatPriorityLabel(alias.priority)}</span>
          <span className={`rounded-full px-2 py-1 text-xs ${alias.recordable ? 'bg-emerald-950 text-emerald-300' : 'bg-gray-800 text-gray-500'}`}>
            Rec {alias.recordable ? 'On' : 'Off'}
          </span>
          <span className={`rounded-full px-2 py-1 text-xs ${alias.streamable ? 'bg-blue-950 text-blue-300' : 'bg-gray-800 text-gray-500'}`}>
            Stream {alias.streamable ? 'On' : 'Off'}
          </span>
        </div>
      </td>
      <td className="px-4 py-2 whitespace-nowrap text-right">
        <div className="flex items-center justify-end gap-1.5">
          <button
            onClick={(e) => { e.stopPropagation(); onClick() }}
            className="rounded bg-gray-800 px-2 py-1 text-xs text-white hover:bg-gray-700 transition-colors"
          >
            Edit
          </button>
          {alias.uuid && (
            <button
              onClick={(e) => { e.stopPropagation(); onDelete(e.currentTarget) }}
              className="rounded bg-red-950 px-2 py-1 text-xs text-red-200 hover:bg-red-900 transition-colors"
            >
              Delete
            </button>
          )}
        </div>
      </td>
    </tr>
  )
}

function EditableIdentifierCard({
  identifier,
  index,
  disabled,
  createIdentifier,
  onChange,
  onRemove,
}: {
  identifier: EditableAliasIdentifier
  index: number
  disabled: boolean
  createIdentifier: (type?: WritableIdentifierType) => EditableAliasIdentifier
  onChange: (identifier: EditableAliasIdentifier) => void
  onRemove: () => void
}) {
  const protocolOptions = getProtocolOptions(identifier.type)

  function update<K extends keyof EditableAliasIdentifier>(key: K, value: EditableAliasIdentifier[K]) {
    onChange({ ...identifier, [key]: value })
  }

  return (
    <div className="rounded-lg border border-gray-800 bg-gray-900 p-3 space-y-3">
      <div className="flex items-center justify-between gap-3">
        <span className="text-sm font-medium text-white">Identifier {index + 1}</span>
        <div className="flex items-center gap-2">
          <select
            aria-label="Identifier type"
            value={identifier.type}
            onChange={(event) => onChange({
              ...createIdentifier(event.target.value as WritableIdentifierType),
              id: identifier.id,
            })}
            disabled={disabled}
            className="rounded border border-gray-700 bg-gray-950 px-2 py-1 text-sm text-white"
          >
            {WRITABLE_IDENTIFIER_TYPES.map((type) => (
              <option key={type} value={type}>{type}</option>
            ))}
          </select>
          <button
            onClick={onRemove}
            disabled={disabled}
            className="rounded bg-red-950 px-2 py-1 text-xs text-red-200 hover:bg-red-900 disabled:opacity-50 transition-colors"
          >
            Remove
          </button>
        </div>
      </div>

      {(identifier.type === 'TALKGROUP' || identifier.type === 'TALKGROUP_RANGE' || identifier.type === 'RADIO_ID' || identifier.type === 'RADIO_ID_RANGE') && (
        <Field label="Protocol">
          <select
            value={identifier.protocol}
            onChange={(event) => update('protocol', event.target.value)}
            disabled={disabled}
            className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
          >
            {protocolOptions.map((option) => (
              <option key={option} value={option}>{option}</option>
            ))}
          </select>
        </Field>
      )}

      {(identifier.type === 'TALKGROUP' || identifier.type === 'RADIO_ID') && (
        <Field label="Value">
          <input
            value={identifier.value}
            onChange={(event) => update('value', event.target.value)}
            disabled={disabled}
            inputMode="numeric"
            className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {(identifier.type === 'TALKGROUP_RANGE' || identifier.type === 'RADIO_ID_RANGE') && (
        <div className="grid gap-3 md:grid-cols-2">
          <Field label="Min Value">
            <input
              value={identifier.minValue}
              onChange={(event) => update('minValue', event.target.value)}
              disabled={disabled}
              inputMode="numeric"
              className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
            />
          </Field>
          <Field label="Max Value">
            <input
              value={identifier.maxValue}
              onChange={(event) => update('maxValue', event.target.value)}
              disabled={disabled}
              inputMode="numeric"
              className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
            />
          </Field>
        </div>
      )}

      {(identifier.type === 'P25_FULLY_QUALIFIED_TALKGROUP' || identifier.type === 'P25_FULLY_QUALIFIED_RADIO_ID') && (
        <div className="grid gap-3 md:grid-cols-3">
          <Field label="WACN">
            <input
              value={identifier.wacn}
              onChange={(event) => update('wacn', event.target.value)}
              disabled={disabled}
              inputMode="numeric"
              className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
            />
          </Field>
          <Field label="System">
            <input
              value={identifier.system}
              onChange={(event) => update('system', event.target.value)}
              disabled={disabled}
              inputMode="numeric"
              className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
            />
          </Field>
          <Field label="Value">
            <input
              value={identifier.value}
              onChange={(event) => update('value', event.target.value)}
              disabled={disabled}
              inputMode="numeric"
              className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
            />
          </Field>
        </div>
      )}

      {identifier.type === 'ESN' && (
        <Field label="ESN">
          <input
            value={identifier.esn}
            onChange={(event) => update('esn', event.target.value)}
            disabled={disabled}
            className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {identifier.type === 'BROADCAST_CHANNEL' && (
        <Field label="Channel Name">
          <input
            value={identifier.channelName}
            onChange={(event) => update('channelName', event.target.value)}
            disabled={disabled}
            className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}
    </div>
  )
}

function EditableActionCard({
  action,
  index,
  disabled,
  onChange,
  onRemove,
}: {
  action: AliasActionDTO
  index: number
  disabled: boolean
  onChange: (action: AliasActionDTO) => void
  onRemove: () => void
}) {
  function update<K extends keyof AliasActionDTO>(key: K, value: AliasActionDTO[K]) {
    onChange({ ...action, [key]: value })
  }

  return (
    <div className="rounded-lg border border-gray-800 bg-gray-900 p-3 space-y-3">
      <div className="flex items-center justify-between gap-3">
        <span className="text-sm font-medium text-white">Action {index + 1}</span>
        <div className="flex items-center gap-2">
          <select
            aria-label="Action type"
            value={action.type}
            onChange={(event) => onChange(createEditableAction(event.target.value as WritableActionType))}
            disabled={disabled}
            className="rounded border border-gray-700 bg-gray-950 px-2 py-1 text-sm text-white"
          >
            {WRITABLE_ACTION_TYPES.map((type) => (
              <option key={type} value={type}>{type}</option>
            ))}
          </select>
          <button
            onClick={onRemove}
            disabled={disabled}
            className="rounded bg-red-950 px-2 py-1 text-xs text-red-200 hover:bg-red-900 disabled:opacity-50 transition-colors"
          >
            Remove
          </button>
        </div>
      </div>

      {action.type === 'BEEP' && (
        <p className="text-xs text-gray-500">Plays a tone on the server host when this alias matches.</p>
      )}

      {action.type === 'CLIP' && (
        <Field label="Clip Path">
          <input
            value={action.path ?? ''}
            onChange={(event) => update('path', event.target.value)}
            disabled={disabled}
            placeholder="/opt/sounds/dispatch.wav"
            className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {action.type === 'SCRIPT' && (
        <Field label="Script Path">
          <input
            value={action.script ?? ''}
            onChange={(event) => update('script', event.target.value)}
            disabled={disabled}
            placeholder="/opt/scripts/notify.sh"
            className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}
    </div>
  )
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="block space-y-1">
      <span className="text-xs text-gray-400">{label}</span>
      {children}
    </label>
  )
}

function SummaryCard({ label, value, description }: { label: string; value: string; description?: string }) {
  return (
    <div className="rounded-lg border border-gray-800 bg-gray-950 px-3 py-2">
      <div className="text-[11px] uppercase tracking-wide text-gray-500">{label}</div>
      <div className="mt-1 text-sm text-white">{value}</div>
      {description && <div className="mt-1 text-xs text-gray-500">{description}</div>}
    </div>
  )
}
