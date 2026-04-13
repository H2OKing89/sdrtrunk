import { cloneElement, useEffect, useId, useMemo, useRef, useState, type ReactElement } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { aliasesApi, broadcastsApi, getApiErrorMessage, type BroadcastConfigDTO, type BroadcastRequest, type BroadcastStateDTO } from '../api/client'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { useDirtyGuard } from '../hooks/useDirtyGuard'
import { PlaylistEditorTabs } from '../components/PlaylistEditorTabs'
import { useStompSubscription } from '../hooks/useStompSubscription'

const NEW_BROADCAST_KEY = '__new_broadcast__'

type BroadcastEditorTab = 'configuration' | 'routing'

function isBroadcastStateDTO(value: unknown): value is BroadcastStateDTO {
  if (typeof value !== 'object' || value === null) {
    return false
  }

  const candidate = value as Record<string, unknown>
  return (
    typeof candidate['id'] === 'string' &&
    typeof candidate['name'] === 'string' &&
    typeof candidate['type'] === 'string' &&
    typeof candidate['enabled'] === 'boolean' &&
    typeof candidate['state'] === 'string' &&
    (candidate['lastBadState'] === null || typeof candidate['lastBadState'] === 'string') &&
    typeof candidate['queueSize'] === 'number' &&
    typeof candidate['streamedCount'] === 'number' &&
    typeof candidate['agedOffCount'] === 'number' &&
    typeof candidate['errorCount'] === 'number'
  )
}

interface DeleteConfirmState {
  id: string
  name: string
  trigger: HTMLElement | null
}

class BroadcastAliasSyncError extends Error {
  savedConfig: BroadcastConfigDTO
  aliasSyncError: unknown
  rollbackError: unknown | null
  wasCreate: boolean

  constructor(
    savedConfig: BroadcastConfigDTO,
    aliasSyncError: unknown,
    rollbackError: unknown | null,
    wasCreate: boolean,
  ) {
    super('Broadcast saved but alias-list synchronization failed')
    this.name = 'BroadcastAliasSyncError'
    this.savedConfig = savedConfig
    this.aliasSyncError = aliasSyncError
    this.rollbackError = rollbackError
    this.wasCreate = wasCreate
  }
}

type BroadcastFieldKey =
  | 'apiKey'
  | 'systemId'
  | 'mountPoint'
  | 'password'
  | 'genre'
  | 'description'
  | 'bitRate'
  | 'feedId'
  | 'systemName'
  | 'streamId'
  | 'userId'

interface BroadcastDraft {
  id: string | null
  name: string
  type: string
  host: string
  port: string
  enabled: boolean
  apiKey: string
  systemId: string
  mountPoint: string
  password: string
  genre: string
  description: string
  bitRate: string
  feedId: string
  systemName: string
  streamId: string
  userId: string
  aliasListNames: string[]
}

interface BroadcastTypeConfig {
  label: string
  description: string
  routeMode: 'Streaming' | 'Call Upload'
  fields: BroadcastFieldKey[]
  requiredFields: BroadcastFieldKey[]
  secretFields?: BroadcastFieldKey[]
  defaults?: Partial<BroadcastDraft>
}

const GENERIC_TYPE_CONFIG: BroadcastTypeConfig = {
  label: 'Broadcast Configuration',
  description: 'Manage the common connection and enablement settings for this broadcast target.',
  routeMode: 'Streaming',
  fields: [],
  requiredFields: [],
}

const BROADCAST_TYPE_CONFIG: Record<string, BroadcastTypeConfig> = {
  BROADCASTIFY: {
    label: 'Broadcastify Feed',
    description: 'Configure the Icecast-style feed endpoint Broadcastify expects, including feed routing metadata.',
    routeMode: 'Streaming',
    fields: ['mountPoint', 'password', 'feedId', 'genre', 'description', 'bitRate'],
    requiredFields: ['mountPoint', 'password', 'feedId'],
    secretFields: ['password'],
    defaults: { port: '80', mountPoint: '/stream', bitRate: '16' },
  },
  BROADCASTIFY_CALL: {
    label: 'Broadcastify Call',
    description: 'Push completed call recordings to the Broadcastify Calls ingest API.',
    routeMode: 'Call Upload',
    fields: ['apiKey', 'systemId'],
    requiredFields: ['apiKey', 'systemId'],
    secretFields: ['apiKey'],
    defaults: { host: 'https://api.broadcastify.com/call-upload', port: '80' },
  },
  ICECAST_HTTP: {
    label: 'Icecast HTTP',
    description: 'Stream live audio to an Icecast 2.4+ server over HTTP with mount-point metadata.',
    routeMode: 'Streaming',
    fields: ['mountPoint', 'password', 'genre', 'description', 'bitRate'],
    requiredFields: ['mountPoint', 'password'],
    secretFields: ['password'],
    defaults: { port: '80', mountPoint: '/stream', bitRate: '16' },
  },
  ICECAST_TCP: {
    label: 'Icecast TCP',
    description: 'Stream live audio to legacy Icecast 2.3-compatible servers over the TCP ingest path.',
    routeMode: 'Streaming',
    fields: ['mountPoint', 'password', 'genre', 'description', 'bitRate'],
    requiredFields: ['mountPoint', 'password'],
    secretFields: ['password'],
    defaults: { port: '80', mountPoint: '/stream', bitRate: '16' },
  },
  OPENMHZ: {
    label: 'OpenMHz',
    description: 'Push completed calls to OpenMHz using the API endpoint and system slug it expects.',
    routeMode: 'Call Upload',
    fields: ['apiKey', 'systemName'],
    requiredFields: ['apiKey', 'systemName'],
    secretFields: ['apiKey'],
    defaults: { host: 'https://api.openmhz.com', port: '80' },
  },
  RDIOSCANNER_CALL: {
    label: 'Rdio Scanner',
    description: 'Push completed calls to Rdio Scanner using its API key and numeric system identifier.',
    routeMode: 'Call Upload',
    fields: ['apiKey', 'systemId'],
    requiredFields: ['apiKey', 'systemId'],
    secretFields: ['apiKey'],
    defaults: { host: 'http://localhost', port: '80' },
  },
  SHOUTCAST_V1: {
    label: 'Shoutcast v1',
    description: 'Configure a Shoutcast v1 stream with authentication and listener-facing stream metadata.',
    routeMode: 'Streaming',
    fields: ['password', 'genre', 'description', 'bitRate'],
    requiredFields: ['password'],
    secretFields: ['password'],
    defaults: { port: '80', bitRate: '16' },
  },
  SHOUTCAST_V2: {
    label: 'Shoutcast v2',
    description: 'Configure a Shoutcast v2 stream with stream identity, user identity, and runtime metadata.',
    routeMode: 'Streaming',
    fields: ['password', 'streamId', 'userId', 'genre', 'bitRate'],
    requiredFields: ['password', 'streamId', 'userId'],
    secretFields: ['password'],
    defaults: { port: '80', bitRate: '16' },
  },
}

function getBroadcastTypeConfig(type: string | null | undefined): BroadcastTypeConfig {
  return type ? BROADCAST_TYPE_CONFIG[type] ?? GENERIC_TYPE_CONFIG : GENERIC_TYPE_CONFIG
}

function createEmptyDraft(type: string): BroadcastDraft {
  const defaults = getBroadcastTypeConfig(type).defaults ?? {}

  return {
    id: null,
    name: '',
    type,
    host: defaults.host ?? '',
    port: defaults.port ?? '80',
    enabled: true,
    apiKey: '',
    systemId: '',
    mountPoint: defaults.mountPoint ?? '',
    password: '',
    genre: '',
    description: '',
    bitRate: defaults.bitRate ?? '',
    feedId: '',
    systemName: '',
    streamId: '',
    userId: '',
    aliasListNames: [],
  }
}

function createBroadcastDraft(config: BroadcastConfigDTO | null, fallbackType: string | null): BroadcastDraft {
  const type = config?.type ?? fallbackType ?? ''
  const base = createEmptyDraft(type)

  if (!config) {
    return base
  }

  return {
    ...base,
    id: config.id,
    name: config.name ?? '',
    host: config.host ?? base.host,
    port: config.port != null ? String(config.port) : base.port,
    enabled: config.enabled,
    systemId: config.systemId != null ? String(config.systemId) : '',
    mountPoint: config.mountPoint ?? base.mountPoint,
    genre: config.genre ?? '',
    description: config.description ?? '',
    bitRate: config.bitRate != null ? String(config.bitRate) : base.bitRate,
    feedId: config.feedId != null ? String(config.feedId) : '',
    systemName: config.systemName ?? '',
    streamId: config.streamId != null ? String(config.streamId) : '',
    userId: config.userId ?? '',
    aliasListNames: config.aliasListNames ?? [],
  }
}

function switchDraftType(draft: BroadcastDraft, nextType: string): BroadcastDraft {
  const next = createEmptyDraft(nextType)
  return {
    ...next,
    name: draft.name,
    enabled: draft.enabled,
    aliasListNames: draft.aliasListNames,
  }
}

function serializeBroadcastDraft(draft: BroadcastDraft | null) {
  if (draft === null) {
    return null
  }

  return JSON.stringify({
    ...draft,
    aliasListNames: [...draft.aliasListNames].sort(),
  })
}

function formatEndpoint(config: Pick<BroadcastConfigDTO, 'host' | 'port'>): string {
  if (config.host && config.port != null) {
    return `${config.host}:${config.port}`
  }

  if (config.host) {
    return config.host
  }

  return '—'
}

function formatDraftEndpoint(draft: BroadcastDraft): string {
  const host = draft.host.trim()
  const port = draft.port.trim()

  if (host && port) {
    return `${host}:${port}`
  }

  if (host) {
    return host
  }

  return 'Not configured'
}

function summarizeBroadcast(config: BroadcastConfigDTO): string {
  const details = [
    config.mountPoint ? `Mount ${config.mountPoint}` : null,
    config.feedId != null ? `Feed ${config.feedId}` : null,
    config.systemId != null ? `System ${config.systemId}` : null,
    config.systemName ? `System ${config.systemName}` : null,
    config.streamId != null ? `Stream ${config.streamId}` : null,
    config.genre ? `Genre ${config.genre}` : null,
  ].filter((value): value is string => Boolean(value))

  return details.slice(0, 2).join(' • ') || 'Common connection settings only'
}

function matchesSearch(config: BroadcastConfigDTO, searchTerm: string): boolean {
  const query = searchTerm.trim().toLowerCase()

  if (!query) {
    return true
  }

  const values = [
    config.name,
    config.type,
    config.host,
    summarizeBroadcast(config),
    ...(config.aliasListNames ?? []),
  ]

  return values.some((value) => value?.toLowerCase().includes(query))
}

function parsePort(value: string): { value?: number; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return { error: 'Port is required.' }
  }

  if (!/^\d+$/.test(trimmed)) {
    return { error: 'Port must be an integer between 1 and 65535.' }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (parsed < 1 || parsed > 65535) {
    return { error: 'Port must be an integer between 1 and 65535.' }
  }

  return { value: parsed }
}

function parseOptionalPositiveInteger(value: string, label: string): { value?: number; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return { value: undefined }
  }

  if (!/^\d+$/.test(trimmed)) {
    return { error: `${label} must be a positive integer.` }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (parsed <= 0) {
    return { error: `${label} must be a positive integer.` }
  }

  return { value: parsed }
}

function buildBroadcastRequest(draft: BroadcastDraft, isEditing: boolean): { request?: BroadcastRequest; error?: string } {
  const name = draft.name.trim()
  if (!name) {
    return { error: 'Configuration name is required.' }
  }

  const type = draft.type.trim()
  if (!type) {
    return { error: 'Broadcast type is required.' }
  }

  const host = draft.host.trim()
  if (!host) {
    return { error: 'Host or endpoint is required.' }
  }

  const port = parsePort(draft.port)
  if (port.error) {
    return { error: port.error }
  }

  const typeConfig = getBroadcastTypeConfig(type)
  const request: BroadcastRequest = {
    name,
    type,
    host,
    port: port.value!,
    enabled: draft.enabled,
  }

  if (typeConfig.fields.includes('apiKey')) {
    const apiKey = draft.apiKey.trim()
    if (!apiKey && !isEditing) {
      return { error: 'API key is required for this broadcast type.' }
    }
    if (apiKey) {
      request.apiKey = apiKey
    }
  }

  if (typeConfig.fields.includes('systemId')) {
    const systemId = parseOptionalPositiveInteger(draft.systemId, 'System ID')
    if (systemId.error) {
      return { error: systemId.error }
    }
    if (typeConfig.requiredFields.includes('systemId') && systemId.value == null) {
      return { error: 'System ID is required for this broadcast type.' }
    }
    if (systemId.value != null) {
      request.systemId = systemId.value
    }
  }

  if (typeConfig.fields.includes('mountPoint')) {
    const mountPoint = draft.mountPoint.trim()
    if (typeConfig.requiredFields.includes('mountPoint') && !mountPoint) {
      return { error: 'Mount point is required for this broadcast type.' }
    }
    if (mountPoint) {
      request.mountPoint = mountPoint
    }
  }

  if (typeConfig.fields.includes('password')) {
    const password = draft.password.trim()
    if (!password && !isEditing) {
      return { error: 'Password is required for this broadcast type.' }
    }
    if (password) {
      request.password = password
    }
  }

  if (typeConfig.fields.includes('genre')) {
    request.genre = draft.genre.trim()
  }

  if (typeConfig.fields.includes('description')) {
    request.description = draft.description.trim()
  }

  if (typeConfig.fields.includes('bitRate')) {
    const bitRate = parseOptionalPositiveInteger(draft.bitRate, 'Bit rate')
    if (bitRate.error) {
      return { error: bitRate.error }
    }
    if (bitRate.value != null) {
      request.bitRate = bitRate.value
    }
  }

  if (typeConfig.fields.includes('feedId')) {
    const feedId = parseOptionalPositiveInteger(draft.feedId, 'Feed ID')
    if (feedId.error) {
      return { error: feedId.error }
    }
    if (typeConfig.requiredFields.includes('feedId') && feedId.value == null) {
      return { error: 'Feed ID is required for this broadcast type.' }
    }
    if (feedId.value != null) {
      request.feedId = feedId.value
    }
  }

  if (typeConfig.fields.includes('systemName')) {
    const systemName = draft.systemName.trim()
    if (typeConfig.requiredFields.includes('systemName') && !systemName) {
      return { error: 'System name is required for this broadcast type.' }
    }
    if (systemName) {
      request.systemName = systemName
    }
  }

  if (typeConfig.fields.includes('streamId')) {
    const streamId = parseOptionalPositiveInteger(draft.streamId, 'Stream ID')
    if (streamId.error) {
      return { error: streamId.error }
    }
    if (typeConfig.requiredFields.includes('streamId') && streamId.value == null) {
      return { error: 'Stream ID is required for this broadcast type.' }
    }
    if (streamId.value != null) {
      request.streamId = streamId.value
    }
  }

  if (typeConfig.fields.includes('userId')) {
    const userId = draft.userId.trim()
    if (typeConfig.requiredFields.includes('userId') && !userId) {
      return { error: 'User ID is required for this broadcast type.' }
    }
    if (userId) {
      request.userId = userId
    }
  }

  return { request }
}

function buildRequestFromConfig(config: BroadcastConfigDTO): BroadcastRequest {
  return {
    name: config.name,
    type: config.type,
    host: config.host,
    port: config.port,
    enabled: config.enabled,
    apiKey: config.apiKey ?? null,
    systemId: config.systemId ?? null,
    mountPoint: config.mountPoint ?? null,
    password: config.password ?? null,
    genre: config.genre ?? null,
    description: config.description ?? null,
    bitRate: config.bitRate ?? null,
    feedId: config.feedId ?? null,
    systemName: config.systemName ?? null,
    streamId: config.streamId ?? null,
    userId: config.userId ?? null,
  }
}

function buildRollbackRequestWithoutSecrets(config: BroadcastConfigDTO): BroadcastRequest {
  const request = buildRequestFromConfig(config)
  delete request.apiKey
  delete request.password
  return request
}

export function Broadcasts() {
  const queryClient = useQueryClient()
  const [searchTerm, setSearchTerm] = useState('')
  const [selectedConfigKey, setSelectedConfigKey] = useState<string | null>(null)
  const [draft, setDraft] = useState<BroadcastDraft | null>(null)
  const [editorTab, setEditorTab] = useState<BroadcastEditorTab>('configuration')
  const [mutationError, setMutationError] = useState<string | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<DeleteConfirmState | null>(null)
  const [streamStates, setStreamStates] = useState<Record<string, BroadcastStateDTO>>({})
  // Tracks the draft as it was last loaded/saved so we can detect unsaved changes.
  const savedDraftRef = useRef<string | null>(null)

  // Live broadcast state pushed every ~5 s
  useStompSubscription('/topic/streams', msg => {
    try {
      const parsed: unknown = JSON.parse(msg.body)
      if (!Array.isArray(parsed)) {
        console.warn('Broadcasts: expected array payload on /topic/streams', parsed)
        return
      }

      const map: Record<string, BroadcastStateDTO> = {}
      let droppedCount = 0

      for (const item of parsed) {
        if (!isBroadcastStateDTO(item)) {
          droppedCount += 1
          continue
        }

        const s = item
        map[s.id] = s
      }

      if (droppedCount > 0) {
        console.warn(`Broadcasts: dropped ${droppedCount} invalid item(s) from /topic/streams`, parsed)
      }

      setStreamStates(map)
    } catch (error) {
      console.warn('Broadcasts: malformed STOMP message on /topic/streams', msg.body, error)
    }
  })

  const { data: configs = [], isLoading, error, isFetching: configsFetching, refetch: refetchConfigs } = useQuery({
    queryKey: ['broadcasts'],
    queryFn: broadcastsApi.getAll,
    refetchInterval: 30_000,
  })

  const { data: types = [], error: typesError, isFetching: typesFetching, refetch: refetchTypes } = useQuery({
    queryKey: ['broadcast-types'],
    queryFn: broadcastsApi.getTypes,
    staleTime: Infinity,
  })

  const { data: aliasLists = [], isFetching: aliasListsFetching, refetch: refetchAliasLists } = useQuery({
    queryKey: ['aliases', 'lists'],
    queryFn: aliasesApi.getLists,
    staleTime: Infinity,
  })

  const filteredConfigs = useMemo(
    () => configs.filter((config) => matchesSearch(config, searchTerm)),
    [configs, searchTerm],
  )

  const selectedConfig = useMemo(() => {
    if (!selectedConfigKey || selectedConfigKey === NEW_BROADCAST_KEY) {
      return null
    }

    return configs.find((config) => config.id === selectedConfigKey) ?? null
  }, [configs, selectedConfigKey])

  useEffect(() => {
    if (selectedConfigKey && selectedConfigKey !== NEW_BROADCAST_KEY && !selectedConfig) {
      savedDraftRef.current = null
      setSelectedConfigKey(null)
      setDraft(null)
      setMutationError(null)
    }
  }, [selectedConfig, selectedConfigKey])

  const saveMutation = useMutation({
    mutationFn: async ({
      id,
      request,
      aliasListNames,
    }: {
      id: string | null
      request: BroadcastRequest
      aliasListNames: string[]
    }) => {
      const wasCreate = !id
      const previousConfig = id ? await broadcastsApi.getById(id) : null

      const savedConfig = id
        ? await broadcastsApi.update(id, request)
        : await broadcastsApi.create(request)

      try {
        const syncedAliasListNames = await broadcastsApi.setAliasLists(savedConfig.id, aliasListNames)
        return { ...savedConfig, aliasListNames: syncedAliasListNames }
      } catch (aliasSyncError) {
        let rollbackError: unknown = null

        try {
          if (wasCreate) {
            await broadcastsApi.delete(savedConfig.id)
          } else if (previousConfig) {
            await broadcastsApi.update(savedConfig.id, buildRollbackRequestWithoutSecrets(previousConfig))
          }
        } catch (rollbackFailure) {
          rollbackError = rollbackFailure
        }

        throw new BroadcastAliasSyncError(savedConfig, aliasSyncError, rollbackError, wasCreate)
      }
    },
    onMutate: () => setMutationError(null),
    onSuccess: (savedConfig) => {
      void queryClient.invalidateQueries({ queryKey: ['broadcasts'] })
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      const newDraft = createBroadcastDraft(savedConfig, savedConfig.type)
      savedDraftRef.current = serializeBroadcastDraft(newDraft)
      setSelectedConfigKey(savedConfig.id)
      setDraft(newDraft)
    },
    onError: (errorValue: unknown) => {
      if (errorValue instanceof BroadcastAliasSyncError) {
        const aliasSyncMessage = getApiErrorMessage(errorValue.aliasSyncError, 'Alias synchronization failed.')
        const rollbackMessage = errorValue.rollbackError
          ? getApiErrorMessage(errorValue.rollbackError, 'Automatic rollback failed.')
          : (errorValue.wasCreate
            ? `New configuration "${errorValue.savedConfig.name}" was rolled back.`
            : `Previous configuration for "${errorValue.savedConfig.name}" was restored.`)

        setMutationError(`Broadcast saved but alias sync failed. ${aliasSyncMessage} ${rollbackMessage}`)
        void queryClient.invalidateQueries({ queryKey: ['broadcasts'] })
        void queryClient.invalidateQueries({ queryKey: ['aliases'] })
        return
      }

      setMutationError(getApiErrorMessage(errorValue, 'Failed to save broadcast configuration.'))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => broadcastsApi.delete(id),
    onMutate: () => setMutationError(null),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['broadcasts'] })
      void queryClient.invalidateQueries({ queryKey: ['aliases'] })
      savedDraftRef.current = null
      setSelectedConfigKey(null)
      setDraft(null)
      setDeleteConfirm(null)
    },
    onError: (errorValue: unknown) => {
      setMutationError(getApiErrorMessage(errorValue, 'Failed to delete broadcast configuration.'))
    },
  })

  function selectConfig(config: BroadcastConfigDTO) {
    const d = createBroadcastDraft(config, config.type)
    savedDraftRef.current = serializeBroadcastDraft(d)
    setSelectedConfigKey(config.id)
    setDraft(d)
    setEditorTab('configuration')
    setMutationError(null)
  }

  function startCreateConfig() {
    const defaultType = types[0] ?? ''
    const d = createBroadcastDraft(null, defaultType)
    savedDraftRef.current = serializeBroadcastDraft(d)
    setSelectedConfigKey(NEW_BROADCAST_KEY)
    setDraft(d)
    setEditorTab('configuration')
    setMutationError(null)
  }

  function startDuplicateConfig() {
    if (!selectedConfig) {
      return
    }

    const duplicatedDraft = createBroadcastDraft(selectedConfig, selectedConfig.type)
    duplicatedDraft.id = null
    duplicatedDraft.name = selectedConfig.name ? `${selectedConfig.name} Copy` : ''
    savedDraftRef.current = serializeBroadcastDraft(duplicatedDraft)
    setSelectedConfigKey(NEW_BROADCAST_KEY)
    setDraft(duplicatedDraft)
    setEditorTab('configuration')
    setMutationError(null)
  }

  async function handleRefresh() {
    setMutationError(null)
    await Promise.all([
      refetchConfigs(),
      refetchTypes(),
      refetchAliasLists(),
    ])
  }

  function resetDraft() {
    if (selectedConfigKey === NEW_BROADCAST_KEY) {
      const d = createBroadcastDraft(null, draft?.type ?? types[0] ?? '')
      savedDraftRef.current = serializeBroadcastDraft(d)
      setDraft(d)
      setEditorTab('configuration')
      setMutationError(null)
      return
    }

    if (selectedConfig) {
      const d = createBroadcastDraft(selectedConfig, selectedConfig.type)
      savedDraftRef.current = serializeBroadcastDraft(d)
      setDraft(d)
      setEditorTab('configuration')
      setMutationError(null)
    }
  }

  function handleSave() {
    if (!draft) {
      return
    }

    const result = buildBroadcastRequest(draft, selectedConfigKey !== NEW_BROADCAST_KEY)
    if (result.error) {
      setMutationError(result.error)
      return
    }

    saveMutation.mutate({
      id: selectedConfigKey === NEW_BROADCAST_KEY ? null : draft.id,
      request: result.request as BroadcastRequest,
      aliasListNames: draft.aliasListNames,
    })
  }

  function handleDelete(trigger: HTMLButtonElement | null) {
    if (!draft?.id) {
      return
    }

    setDeleteConfirm({ id: draft.id, name: draft.name, trigger })
  }

  function handleConfirmDelete() {
    if (!deleteConfirm) {
      return
    }

    deleteMutation.mutate(deleteConfirm.id)
  }

  function handleCancelDelete() {
    if (deleteMutation.isPending) {
      return
    }

    setDeleteConfirm(null)
  }

  const mutationPending = saveMutation.isPending || deleteMutation.isPending
  const refreshPending = configsFetching || typesFetching || aliasListsFetching
  const activeTypeConfig = getBroadcastTypeConfig(draft?.type)

  // Dirty detection for unsaved broadcast configuration changes.
  const serializedDraft = useMemo(() => serializeBroadcastDraft(draft), [draft])
  const isDirty = serializedDraft !== null && serializedDraft !== savedDraftRef.current
  const { navigationConfirmOpen, confirmNavigation, cancelNavigation } = useDirtyGuard(isDirty)

  if (isLoading) {
    return <p className="text-gray-400">Loading…</p>
  }

  if (error) {
    return <p className="text-red-400">Failed to load broadcast configurations.</p>
  }

  return (
    <>
      <PlaylistEditorTabs />
      <div className="space-y-4 min-h-0">
      <div className="flex flex-col gap-3 xl:flex-row xl:items-end xl:justify-between">
        <div>
          <h1 className="text-xl font-bold text-white">Broadcast Configurations</h1>
          <p className="mt-1 text-sm text-gray-500">
            Manage each streaming or call-upload target as a real broadcast tool, including its type-specific fields and alias-list routing.
          </p>
        </div>
        <div className="flex flex-wrap gap-2 xl:justify-end">
          <input
            value={searchTerm}
            onChange={(event) => setSearchTerm(event.target.value)}
            placeholder="Search configs, endpoints, routing…"
            className="min-w-72 rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
          <button
            onClick={() => { void handleRefresh() }}
            disabled={refreshPending}
            className="rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white transition-colors hover:bg-gray-800 disabled:opacity-50"
          >
            {refreshPending ? 'Refreshing…' : 'Refresh'}
          </button>
          <button
            onClick={startCreateConfig}
            disabled={types.length === 0 || Boolean(typesError)}
            className="rounded bg-blue-700 px-3 py-2 text-sm text-white transition-colors hover:bg-blue-600 disabled:opacity-50"
          >
            + New Broadcast
          </button>
          {(types.length === 0 || Boolean(typesError)) && (
            <p className="self-center text-xs text-amber-300">
              {typesError ? 'Failed to load types' : 'No broadcast types available'}
            </p>
          )}
        </div>
      </div>

      <div className="grid gap-4 min-h-0 xl:grid-cols-[minmax(0,1.1fr)_minmax(380px,0.9fr)]">
        <section className="min-w-0 overflow-hidden rounded-lg border border-gray-800 bg-gray-950">
          <div className="flex items-center justify-between border-b border-gray-800 bg-gray-900 px-4 py-3">
            <span className="text-sm font-medium text-white">Broadcast Targets</span>
            <span className="text-xs text-gray-400">{filteredConfigs.length} shown</span>
          </div>
          {filteredConfigs.length === 0 ? (
            <p className="p-4 text-sm text-gray-500">No broadcast configurations match the current filter.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-gray-900 text-xs uppercase tracking-wide text-gray-400">
                  <tr>
                    <th className="px-4 py-3 text-left">Name</th>
                    <th className="px-4 py-3 text-left">Type</th>
                    <th className="px-4 py-3 text-left">Endpoint</th>
                    <th className="px-4 py-3 text-left">Routing</th>
                    <th className="px-4 py-3 text-left">Details</th>
                    <th className="px-4 py-3 text-left">State</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-800">
                  {filteredConfigs.map((config) => (
                    <BroadcastRow
                      key={config.id}
                      config={config}
                      streamState={streamStates[config.id] ?? null}
                      selected={config.id === selectedConfigKey}
                      onClick={() => selectConfig(config)}
                    />
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="min-w-0 rounded-lg border border-gray-800 bg-gray-900 p-4 space-y-4">
          {!draft ? (
            <div className="flex h-full min-h-96 items-center justify-center rounded-lg border border-dashed border-gray-800 bg-gray-950 text-center text-sm text-gray-500">
              Select a broadcast target to edit it, or create a new broadcast target.
            </div>
          ) : (
            <>
              <div className="flex items-start justify-between gap-4">
                <div>
                  <h2 className="text-lg font-semibold text-white">
                    {selectedConfigKey === NEW_BROADCAST_KEY ? 'New Broadcast Target' : draft.name || 'Edit Broadcast Target'}
                  </h2>
                  <p className="mt-1 text-sm text-gray-500">{activeTypeConfig.description}</p>
                </div>
                <span className="rounded-full bg-gray-800 px-2 py-1 text-xs text-gray-300">
                  {selectedConfigKey === NEW_BROADCAST_KEY ? 'Creating' : activeTypeConfig.routeMode}
                </span>
              </div>

              {mutationError && <p className="text-sm text-red-400">{mutationError}</p>}

              {(activeTypeConfig.secretFields?.length ?? 0) > 0 && selectedConfigKey !== NEW_BROADCAST_KEY && (
                <div className="rounded border border-amber-900 bg-amber-950/40 p-3 text-sm text-amber-200">
                  API keys and passwords are write-only in the current API. Leave those fields blank to keep the existing secret, or enter a new value to replace it.
                </div>
              )}

              <div className="grid gap-3 md:grid-cols-2">
                <Field label="Configuration Name *">
                  <input
                    value={draft.name}
                    onChange={(event) => setDraft((current) => current ? { ...current, name: event.target.value } : current)}
                    className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                  />
                </Field>

                {selectedConfigKey === NEW_BROADCAST_KEY ? (
                  <Field label="Broadcast Type *">
                    <select
                      value={draft.type}
                      onChange={(event) => setDraft((current) => current ? switchDraftType(current, event.target.value) : current)}
                      className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                    >
                      <option value="">Select a type</option>
                      {types.map((type) => (
                        <option key={type} value={type}>{getBroadcastTypeConfig(type).label}</option>
                      ))}
                    </select>
                  </Field>
                ) : (
                  <Field label="Broadcast Type">
                    <div className="rounded border border-gray-800 bg-gray-950 px-3 py-2 text-sm text-gray-300">
                      {activeTypeConfig.label}
                    </div>
                  </Field>
                )}

                <Field label="Host / Endpoint *">
                  <input
                    value={draft.host}
                    onChange={(event) => setDraft((current) => current ? { ...current, host: event.target.value } : current)}
                    className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                  />
                </Field>

                <Field label="Port *">
                  <input
                    value={draft.port}
                    onChange={(event) => setDraft((current) => current ? { ...current, port: event.target.value } : current)}
                    inputMode="numeric"
                    className="w-full rounded border border-gray-700 bg-gray-950 px-3 py-2 text-sm text-white"
                  />
                </Field>
              </div>

              <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
                <SummaryCard label="Route Mode" value={activeTypeConfig.routeMode} />
                <SummaryCard label="Endpoint" value={formatDraftEndpoint(draft)} />
                <SummaryCard label="Alias Lists" value={draft.aliasListNames.length > 0 ? `${draft.aliasListNames.length}` : 'Unassigned'} />
                <SummaryCard label="Enabled" value={draft.enabled ? 'Yes' : 'No'} />
              </div>

              <div className="inline-flex rounded-lg border border-gray-800 bg-gray-950 p-1">
                <button
                  onClick={() => setEditorTab('configuration')}
                  className={`rounded-md px-3 py-1.5 text-sm transition-colors ${editorTab === 'configuration' ? 'bg-blue-700 text-white' : 'text-gray-400 hover:text-white'}`}
                >
                  Configuration
                </button>
                <button
                  onClick={() => setEditorTab('routing')}
                  className={`rounded-md px-3 py-1.5 text-sm transition-colors ${editorTab === 'routing' ? 'bg-blue-700 text-white' : 'text-gray-400 hover:text-white'}`}
                >
                  Alias Routing
                </button>
              </div>

              {editorTab === 'configuration' ? (
                <>
                  <ToggleField
                    label="Enabled on startup"
                    description="Disabled broadcast targets stay configured but do not auto-connect or auto-upload until re-enabled."
                    checked={draft.enabled}
                    onChange={(checked) => setDraft((current) => current ? { ...current, enabled: checked } : current)}
                  />

                  {activeTypeConfig.fields.length > 0 && (
                    <div className="space-y-3 rounded-lg border border-gray-800 bg-gray-950 p-4">
                      <div>
                        <h3 className="text-sm font-semibold text-white">Type-Specific Settings</h3>
                        <p className="text-xs text-gray-500">
                          These fields change with the target type so the editor behaves like the desktop streaming configuration instead of a one-size-fits-all socket form.
                        </p>
                      </div>

                      <TypeSpecificFields draft={draft} setDraft={setDraft} />
                    </div>
                  )}
                </>
              ) : (
                <div className="space-y-3 rounded-lg border border-gray-800 bg-gray-950 p-4">
                  <div>
                    <h3 className="text-sm font-semibold text-white">Alias-List Routing</h3>
                    <p className="text-xs text-gray-500">
                      Saving this section updates the alias lists that contain a BROADCAST_CHANNEL identifier for this broadcast target.
                    </p>
                  </div>

                  {aliasLists.length === 0 ? (
                    <p className="text-sm text-gray-500">No alias lists are defined yet.</p>
                  ) : (
                    <div className="grid gap-2 sm:grid-cols-2">
                      {aliasLists.map((aliasListName) => (
                        <label key={aliasListName} className="flex items-center gap-3 rounded border border-gray-800 bg-gray-900 px-3 py-2 text-sm text-gray-200">
                          <input
                            type="checkbox"
                            checked={draft.aliasListNames.includes(aliasListName)}
                            onChange={() => setDraft((current) => {
                              if (!current) {
                                return current
                              }

                              return current.aliasListNames.includes(aliasListName)
                                ? { ...current, aliasListNames: current.aliasListNames.filter((value) => value !== aliasListName) }
                                : { ...current, aliasListNames: [...current.aliasListNames, aliasListName] }
                            })}
                            className="h-4 w-4 rounded"
                          />
                          <span className="truncate">{aliasListName}</span>
                        </label>
                      ))}
                    </div>
                  )}
                </div>
              )}

              <div className="flex flex-wrap gap-2">
                <button
                  onClick={handleSave}
                  disabled={mutationPending}
                  className="rounded bg-blue-700 px-4 py-2 text-sm text-white transition-colors hover:bg-blue-600 disabled:opacity-50"
                >
                  {saveMutation.isPending ? 'Saving…' : 'Save Broadcast'}
                </button>
                <button
                  onClick={resetDraft}
                  disabled={mutationPending}
                  className="rounded bg-gray-800 px-4 py-2 text-sm text-white transition-colors hover:bg-gray-700 disabled:opacity-50"
                >
                  Reset
                </button>
                {selectedConfigKey !== NEW_BROADCAST_KEY && selectedConfig && (
                  <button
                    onClick={startDuplicateConfig}
                    disabled={mutationPending}
                    className="rounded bg-slate-700 px-4 py-2 text-sm text-white transition-colors hover:bg-slate-600 disabled:opacity-50"
                  >
                    Duplicate as New
                  </button>
                )}
                {selectedConfigKey !== NEW_BROADCAST_KEY && draft.id && (
                  <button
                    onClick={(event) => handleDelete(event.currentTarget)}
                    disabled={deleteMutation.isPending}
                    className="rounded bg-red-900 px-4 py-2 text-sm text-white transition-colors hover:bg-red-800 disabled:opacity-50"
                  >
                    {deleteMutation.isPending ? 'Deleting…' : 'Delete'}
                  </button>
                )}
              </div>
            </>
          )}
        </section>
      </div>

      {navigationConfirmOpen && (
        <ConfirmationModal
          title="Discard unsaved changes?"
          description="You have unsaved broadcast configuration changes. Leave without saving?"
          confirmLabel="Leave page"
          cancelLabel="Stay"
          onConfirm={confirmNavigation}
          onCancel={cancelNavigation}
        />
      )}

      {deleteConfirm && (
        <ConfirmationModal
          title="Delete broadcast configuration"
          description={`Delete broadcast configuration "${deleteConfirm.name}"?`}
          confirmLabel="Delete"
          confirmBusy={deleteMutation.isPending}
          errorMessage={deleteMutation.isError
            ? getApiErrorMessage(deleteMutation.error, 'Failed to delete broadcast configuration.')
            : null}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={handleConfirmDelete}
          onCancel={handleCancelDelete}
        />
      )}
      </div>
    </>
  )
}

const STREAM_STATE_STYLE: Record<string, string> = {
  CONNECTED: 'bg-emerald-950 text-emerald-300',
  CONNECTING: 'bg-yellow-950 text-yellow-300',
  DISCONNECTED: 'bg-gray-800 text-gray-400',
  ERROR: 'bg-red-950 text-red-400',
}

function BroadcastRow({
  config,
  streamState,
  selected,
  onClick,
}: {
  config: BroadcastConfigDTO
  streamState: BroadcastStateDTO | null
  selected: boolean
  onClick: () => void
}) {
  const typeConfig = getBroadcastTypeConfig(config.type)
  const aliasListNames = config.aliasListNames ?? []
  const stateStyle = streamState ? (STREAM_STATE_STYLE[streamState.state] ?? 'bg-gray-800 text-gray-400') : null

  return (
    <tr
      className={`cursor-pointer transition-colors ${selected ? 'bg-blue-950/40' : 'bg-gray-950 hover:bg-gray-900'}`}
      onClick={onClick}
    >
      <td className="px-4 py-3 text-white font-medium">{config.name}</td>
      <td className="px-4 py-3 text-gray-300">
        <span className="rounded-full bg-gray-800 px-2 py-1 text-xs text-blue-300">{typeConfig.label}</span>
      </td>
      <td className="px-4 py-3 font-mono text-xs text-gray-400">{formatEndpoint(config)}</td>
      <td className="px-4 py-3">
        <div className="flex flex-wrap gap-1.5">
          {aliasListNames.length > 0 ? aliasListNames.map((aliasListName) => (
            <span key={aliasListName} className="rounded-full border border-gray-700 px-2 py-1 text-xs text-gray-300">
              {aliasListName}
            </span>
          )) : <span className="text-xs text-gray-500">Unassigned</span>}
        </div>
      </td>
      <td className="px-4 py-3 text-sm text-gray-400">{summarizeBroadcast(config)}</td>
      <td className="px-4 py-3">
        <div className="flex flex-wrap items-center gap-1.5">
          <span className={`rounded-full px-2 py-1 text-xs ${config.enabled ? 'bg-emerald-950 text-emerald-300' : 'bg-gray-800 text-gray-500'}`}>
            {config.enabled ? 'Enabled' : 'Disabled'}
          </span>
          {stateStyle && streamState && (
            <span className={`rounded-full px-2 py-1 text-xs ${stateStyle}`} title={streamState?.lastBadState ?? undefined}>
              {streamState.state}
            </span>
          )}
          {streamState && streamState.streamedCount > 0 && (
            <span className="text-xs text-gray-500">{streamState.streamedCount.toLocaleString()} streamed</span>
          )}
          {streamState && streamState.errorCount > 0 && (
            <span className="text-xs text-red-400">{streamState.errorCount} err</span>
          )}
        </div>
      </td>
    </tr>
  )
}

function TypeSpecificFields({
  draft,
  setDraft,
}: {
  draft: BroadcastDraft
  setDraft: React.Dispatch<React.SetStateAction<BroadcastDraft | null>>
}) {
  const typeConfig = getBroadcastTypeConfig(draft.type)

  const update = <K extends keyof BroadcastDraft>(field: K, value: BroadcastDraft[K]) => {
    setDraft((current) => current ? { ...current, [field]: value } : current)
  }

  return (
    <div className="grid gap-3 md:grid-cols-2">
      {typeConfig.fields.includes('apiKey') && (
        <Field label="API Key">
          <input
            value={draft.apiKey}
            onChange={(event) => update('apiKey', event.target.value)}
            type="password"
            placeholder="Leave blank to keep the current key"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('systemId') && (
        <Field label="System ID">
          <input
            value={draft.systemId}
            onChange={(event) => update('systemId', event.target.value)}
            inputMode="numeric"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('mountPoint') && (
        <Field label="Mount Point">
          <input
            value={draft.mountPoint}
            onChange={(event) => update('mountPoint', event.target.value)}
            placeholder="/dispatch"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('password') && (
        <Field label="Password">
          <input
            value={draft.password}
            onChange={(event) => update('password', event.target.value)}
            type="password"
            placeholder="Leave blank to keep the current password"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('feedId') && (
        <Field label="Feed ID">
          <input
            value={draft.feedId}
            onChange={(event) => update('feedId', event.target.value)}
            inputMode="numeric"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('streamId') && (
        <Field label="Stream ID">
          <input
            value={draft.streamId}
            onChange={(event) => update('streamId', event.target.value)}
            inputMode="numeric"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('userId') && (
        <Field label="User ID">
          <input
            value={draft.userId}
            onChange={(event) => update('userId', event.target.value)}
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('systemName') && (
        <Field label="System Name / Slug">
          <input
            value={draft.systemName}
            onChange={(event) => update('systemName', event.target.value)}
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('bitRate') && (
        <Field label="Bit Rate (kbps)">
          <input
            value={draft.bitRate}
            onChange={(event) => update('bitRate', event.target.value)}
            inputMode="numeric"
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('genre') && (
        <Field label="Genre">
          <input
            value={draft.genre}
            onChange={(event) => update('genre', event.target.value)}
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}

      {typeConfig.fields.includes('description') && (
        <Field label="Description">
          <textarea
            value={draft.description}
            onChange={(event) => update('description', event.target.value)}
            rows={3}
            className="w-full rounded border border-gray-700 bg-gray-900 px-3 py-2 text-sm text-white"
          />
        </Field>
      )}
    </div>
  )
}

function Field({ label, children }: { label: string; children: ReactElement<{ id?: string }> }) {
  const id = useId()
  return (
    <label htmlFor={id} className="block space-y-1">
      <span className="text-xs text-gray-400">{label}</span>
      {cloneElement(children, { id })}
    </label>
  )
}

function SummaryCard({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-gray-800 bg-gray-950 px-3 py-2">
      <div className="text-[11px] uppercase tracking-wide text-gray-500">{label}</div>
      <div className="mt-1 text-sm text-white">{value}</div>
    </div>
  )
}

function ToggleField({
  label,
  description,
  checked,
  onChange,
}: {
  label: string
  description: string
  checked: boolean
  onChange: (checked: boolean) => void
}) {
  return (
    <label className="flex items-start gap-3 rounded-lg border border-gray-800 bg-gray-950 px-3 py-3 text-sm text-gray-200">
      <input
        type="checkbox"
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
        className="mt-0.5 h-4 w-4 rounded"
      />
      <span>
        <span className="block font-medium text-white">{label}</span>
        <span className="mt-1 block text-xs text-gray-500">{description}</span>
      </span>
    </label>
  )
}
