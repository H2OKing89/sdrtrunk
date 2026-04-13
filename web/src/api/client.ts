import axios, { type AxiosInstance } from 'axios'
import {
  type AddRecordingRequest,
  type AliasRequestDto,
  type AuthTokenDto,
  type BroadcastConfigDtoWritable,
  type ChannelRequestDto,
  type TunerDto,
  createAlias as generatedCreateAlias,
  createAliasList as generatedCreateAliasList,
  createBroadcastConfig as generatedCreateBroadcastConfig,
  createChannel as generatedCreateChannel,
  createPlaylist as generatedCreatePlaylist,
  cloneChannel as generatedCloneChannel,
  clonePlaylist as generatedClonePlaylist,
  decode as generatedDecode,
  deleteAlias as generatedDeleteAlias,
  deleteAliasList as generatedDeleteAliasList,
  deleteBroadcastConfig as generatedDeleteBroadcastConfig,
  deleteChannel as generatedDeleteChannel,
  deletePlaylist as generatedDeletePlaylist,
  deleteRecording as generatedDeleteRecording,
  getAliasesByList as generatedGetAliasesByList,
  getAliasLists as generatedGetBroadcastAliasLists,
  getAliasListNames as generatedGetAliasListNames,
  getActiveChannels as generatedGetActiveChannels,
  getActivePlaylist as generatedGetActivePlaylist,
  getAllAliases as generatedGetAllAliases,
  getAllBroadcastConfigs as generatedGetAllBroadcastConfigs,
  getAllChannels as generatedGetAllChannels,
  getAllTuners as generatedGetAllTuners,
  getBroadcastConfig as generatedGetBroadcastConfig,
  getBroadcastTypes as generatedGetBroadcastTypes,
  getChannel as generatedGetChannel,
  getChannelByUuid as generatedGetChannelByUuid,
  getChannelTypeOptions as generatedGetChannelTypeOptions,
  getDecoderDefaults as generatedGetDecoderDefaults,
  getDecodeEventHistory as generatedGetDecodeEventHistory,
  getEvents as generatedGetEvents,
  getInfo as generatedGetInfo,
  getLatestRelease as generatedGetLatestRelease,
  getLogs as generatedGetLogs,
  getMessageHistory as generatedGetMessageHistory,
  getPaths as generatedGetPaths,
  getPlaylists as generatedGetPlaylists,
  getResources as generatedGetResources,
  getStatus as generatedGetSystemStatus,
  getStatus1 as generatedGetJmbeStatus,
  getStatus2 as generatedGetCalibrationStatus,
  getTuner as generatedGetTuner,
  listRecordings as generatedListRecordings,
  login1 as generatedLogin,
  logout as generatedLogout,
  queryToken as generatedQueryToken,
  refresh as generatedRefresh,
  registerPlaylist as generatedRegisterPlaylist,
  removeKnownPlaylist as generatedRemoveKnownPlaylist,
  removeRecordingTuner as generatedRemoveRecordingTuner,
  renameAliasList as generatedRenameAliasList,
  reset as generatedCalibrationReset,
  run as generatedCalibrationRun,
  addRecordingTuner as generatedAddRecordingTuner,
  setAliasLists as generatedSetAliasLists,
  setEnabled as generatedSetEnabled,
  setFrequencyByName as generatedSetFrequency,
  setPath as generatedSetPath,
  startChannel as generatedStartChannel,
  startDownload as generatedJmbeStartDownload,
  stopChannel as generatedStopChannel,
  switchActivePlaylist as generatedSwitchActivePlaylist,
  updateAlias as generatedUpdateAlias,
  updateBroadcastConfig as generatedUpdateBroadcastConfig,
  updateChannel as generatedUpdateChannel,
  updateCalibrationPreferences as generatedUpdateCalibrationPreferences,
  updateTuner as generatedUpdateTuner,
} from './generated'
import { createClient as createGeneratedClient } from './generated/client'
import { useAuthStore } from '../store/authStore'

export const apiClient = axios.create({
  baseURL: '/api/v1',
  headers: { 'Content-Type': 'application/json' },
})

const generatedApiAxios = axios.create({
  headers: { 'Content-Type': 'application/json' },
})

export function getApiErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { detail?: string; message?: string } | undefined
    if (typeof data?.detail === 'string' && data.detail.trim()) {
      return data.detail
    }
    if (typeof data?.message === 'string' && data.message.trim()) {
      return data.message
    }
  }

  return error instanceof Error ? error.message : fallback
}

// ── Auth API — separate axios instance (no interceptors to avoid refresh loops) ──

export type AuthTokenDTO = AuthTokenDto

const authClient = axios.create({
  headers: { 'Content-Type': 'application/json' },
})

const generatedApiClient = createGeneratedClient({ axios: generatedApiAxios, baseURL: '' })
const generatedAuthClient = createGeneratedClient({ axios: authClient, baseURL: '' })

const generatedApiOptions = {
  client: generatedApiClient,
  throwOnError: true as const,
}

const generatedAuthOptions = {
  client: generatedAuthClient,
  throwOnError: true as const,
}

function mapChannelRequestToDto(req: ChannelRequest): ChannelRequestDto {
  const decoderType = req.decoderType?.trim() ?? ''

  const dto: Pick<ChannelRequestDto, 'name'> & Partial<ChannelRequestDto> = {
    name: req.name ?? '',
    ...(req.system !== undefined ? { system: req.system } : {}),
    ...(req.site !== undefined ? { site: req.site } : {}),
    ...(req.aliasListName !== undefined ? { aliasListName: req.aliasListName } : {}),
    ...(req.frequencyHz !== undefined ? { frequencyHz: req.frequencyHz } : {}),
    ...(req.autoStart !== undefined ? { autoStart: req.autoStart } : {}),
    ...(req.frequencyList !== undefined ? { frequencyList: req.frequencyList } : {}),
    ...(req.preferredTuner !== undefined ? { preferredTuner: req.preferredTuner } : {}),
    ...(req.preferredFrequencyHz !== undefined ? { preferredFrequencyHz: req.preferredFrequencyHz } : {}),
    ...(req.frequencyRotationDelayMs !== undefined ? { frequencyRotationDelayMs: req.frequencyRotationDelayMs } : {}),
    ...(req.autoStartOrder !== undefined ? { autoStartOrder: req.autoStartOrder } : {}),
  }

  if (decoderType) {
    dto.decoderType = decoderType
  }

  if (req.decoderConfig !== undefined) {
    dto.decoderConfig = req.decoderConfig
  }

  if (req.auxiliaryDecoders !== undefined) {
    dto.auxiliaryDecoders = req.auxiliaryDecoders
  }

  if (req.recordingTypes !== undefined) {
    dto.recordingTypes = req.recordingTypes
  }

  if (req.eventLogTypes !== undefined) {
    dto.eventLogTypes = req.eventLogTypes
  }

  return dto as ChannelRequestDto
}

function buildEventHistoryQuery(query: EventHistoryQuery) {
  return Object.fromEntries(
    Object.entries(query).filter(([, value]) => value !== undefined),
  ) as NonNullable<Parameters<typeof generatedGetEvents>[0]>['query']
}

export const authApi = {
  login: async (username: string, password: string) => {
    const response = await generatedLogin({
      ...generatedAuthOptions,
      body: { username, password },
    })

    return response.data
  },
  queryToken: async (accessToken: string) => {
    const response = await generatedQueryToken({
      ...generatedAuthOptions,
      headers: { Authorization: `Bearer ${accessToken}` },
    })

    return response.data
  },
  refresh: async () => {
    const response = await generatedRefresh(generatedAuthOptions)
    return response.data
  },
  logout: async () => {
    await generatedLogout(generatedAuthOptions)
    return undefined
  },
}

// ── Silent refresh on 401 ─────────────────────────────────────────────────────

// Tracks whether a refresh is already in flight to avoid parallel refresh races.
let refreshPromise: Promise<string | null> | null = null

// ── Bearer token request interceptor ─────────────────────────────────────────

function applyAuthenticatedInterceptors(client: AxiosInstance) {
  client.interceptors.request.use((config) => {
    const accessToken = useAuthStore.getState().accessToken
    if (accessToken) {
      config.headers['Authorization'] = `Bearer ${accessToken}`
    }
    return config
  })

  client.interceptors.response.use(
    (response) => response,
    async (error) => {
      const originalRequest = error?.config

      if (!originalRequest) {
        return Promise.reject(error)
      }

      if (error.response?.status === 401 && !originalRequest._retried) {
        originalRequest._retried = true

        if (!refreshPromise) {
          const { username: refreshUsername } = useAuthStore.getState()
          refreshPromise = authApi.refresh()
            .then(({ accessToken, expiresIn }) => {
              useAuthStore.getState().setAccessToken(accessToken, expiresIn, refreshUsername)
              return accessToken
            })
            .catch(() => {
              useAuthStore.getState().logout()
              return null
            })
            .finally(() => {
              refreshPromise = null
            })
        }

        const newToken = await refreshPromise
        if (newToken) {
          originalRequest.headers = originalRequest.headers ?? {}
          originalRequest.headers['Authorization'] = `Bearer ${newToken}`
          return client(originalRequest)
        }
      }

      return Promise.reject(error)
    },
  )
}

applyAuthenticatedInterceptors(apiClient)
applyAuthenticatedInterceptors(generatedApiAxios)

// ── Typed API helpers ─────────────────────────────────────────────────────────

export interface SystemStatusDTO {
  uptimeSeconds: number
  cpuPercent: number
  heapUsedMb: number
  heapTotalMb: number
  threadCount: number
  activeChannels: number
  activeTuners: number
}

export interface SystemInfoDTO {
  version: string
  os: string
  jvm: string
  jvmVendor: string
  startTimeEpochMs: number
}

export interface SystemResourcesDTO {
  cpuPercent: number
  heapUsedMb: number
  heapTotalMb: number
  threadCount: number
}

export interface SystemPathsDTO {
  applicationLogs: string
  recordings: string
  eventLogs: string
  screenCaptures: string
  playlists: string
  streaming: string
}

export interface MapTrackPointDTO {
  latitude: number
  longitude: number
  timestampMs: number
}

export interface MapEntityDTO {
  id: string
  label: string
  latitude: number | null
  longitude: number | null
  lastSeen: number
  protocol: string | null
  aliasColor: string | null
  aliasIcon: string | null
  trackHistory: MapTrackPointDTO[]
}

export interface MapViewSettingsDTO {
  latitude: number
  longitude: number
  zoom: number
}

export interface ChannelDTO {
  id: number
  uuid: string | null
  name: string
  system: string | null
  site: string | null
  aliasListName: string | null
  decoderType: string | null
  frequencyList: number[]
  enabled: boolean
  processing: boolean
  autoStart: boolean
  decoderConfig: Record<string, unknown> | null
  auxiliaryDecoders: string[]
  recordingTypes: string[]
  eventLogTypes: string[]
  autoStartOrder: number | null
  preferredTuner: string | null
  preferredFrequencyHz: number | null
  frequencyRotationDelayMs: number | null
}

export interface ChannelRequest {
  name?: string
  system?: string
  site?: string
  aliasListName?: string
  frequencyHz?: number
  frequencyList?: number[]
  decoderType?: string
  decoderConfig?: Record<string, unknown>
  auxiliaryDecoders?: string[]
  recordingTypes?: string[]
  eventLogTypes?: string[]
  autoStart?: boolean
  preferredTuner?: string
  preferredFrequencyHz?: number
  frequencyRotationDelayMs?: number
  autoStartOrder?: number
}

export interface ChannelTypeOptionsDTO {
  decoderTypes: string[]
  auxiliaryDecoders: string[]
  recordingTypes: string[]
  eventLogTypes: string[]
}

export interface TunerDTO {
  id: string
  type: string
  name: string
  centerFrequencyHz: number | null
  sampleRate: number | null
  enabled: boolean
  status: 'ENABLED' | 'ERROR' | 'DISABLED' | 'REMOVED' | string
  frequencyCorrection?: number | null
  biasTEnabled?: boolean | null
  lnaGain?: number | null
  ifGain?: number | null
  mixerGain?: number | null
  lnaAgc?: boolean | null
  mixerAgc?: boolean | null
  agcMode?: string | null
  basebandGainReduction?: number | null
  antennaSelection?: string | null
  recordingPath?: string | null
}

export const systemApi = {
  getStatus: async () => {
    const response = await generatedGetSystemStatus(generatedApiOptions)
    return response.data as SystemStatusDTO
  },
  getInfo: async () => {
    const response = await generatedGetInfo(generatedApiOptions)
    return response.data as SystemInfoDTO
  },
  getResources: async () => {
    const response = await generatedGetResources(generatedApiOptions)
    return response.data as SystemResourcesDTO
  },
  getPaths: async () => {
    const response = await generatedGetPaths(generatedApiOptions)
    return response.data as SystemPathsDTO
  },
  savePlaylist: () => apiClient.post('/system/playlist/save'),
  reloadPlaylist: () => apiClient.post('/system/playlist/reload'),
}

export const mapApi = {
  getEntities: () => apiClient.get<MapEntityDTO[]>('/map/entities').then(r => r.data),
  deleteEntity: (id: string) => apiClient.delete(`/map/entities/${encodeURIComponent(id)}`),
  deleteAllEntities: () => apiClient.delete('/map/entities'),
  getView: () => apiClient.get<MapViewSettingsDTO>('/map/view').then(r => r.data),
  updateView: (view: MapViewSettingsDTO) =>
    apiClient.put<MapViewSettingsDTO>('/map/view', view).then(r => r.data),
}

export const channelsApi = {
  getAll: async () => {
    const response = await generatedGetAllChannels({ ...generatedApiOptions })
    return response.data as ChannelDTO[]
  },
  getActive: async () => {
    const response = await generatedGetActiveChannels({ ...generatedApiOptions })
    return response.data as ChannelDTO[]
  },
  getTypeOptions: async () => {
    const response = await generatedGetChannelTypeOptions({ ...generatedApiOptions })
    return response.data as ChannelTypeOptionsDTO
  },
  getById: async (id: number) => {
    const response = await generatedGetChannel({ ...generatedApiOptions, path: { id } })
    return response.data as ChannelDTO
  },
  getByUuid: async (uuid: string) => {
    const response = await generatedGetChannelByUuid({ ...generatedApiOptions, path: { uuid } })
    return response.data as ChannelDTO
  },
  getDecoderDefaults: async (decoderType: string) => {
    const response = await generatedGetDecoderDefaults({ ...generatedApiOptions, path: { decoderType } })
    return response.data as Record<string, unknown>
  },
  getEventHistory: async (uuid: string) => {
    const response = await generatedGetDecodeEventHistory({ ...generatedApiOptions, path: { uuid } })
    return response.data as DecodeEventDTO[]
  },
  getMessageHistory: async (uuid: string) => {
    const response = await generatedGetMessageHistory({ ...generatedApiOptions, path: { uuid } })
    return response.data as MessageHistoryDTO[]
  },
  create: async (req: ChannelRequest) => {
    const response = await generatedCreateChannel({ ...generatedApiOptions, body: mapChannelRequestToDto(req) })
    return response.data as unknown as ChannelDTO
  },
  update: async (uuid: string, req: ChannelRequest) => {
    const response = await generatedUpdateChannel({
      ...generatedApiOptions,
      path: { uuid },
      body: mapChannelRequestToDto(req),
    })
    return response.data as unknown as ChannelDTO
  },
  clone: async (uuid: string) => {
    const response = await generatedCloneChannel({ ...generatedApiOptions, path: { uuid } })
    return response.data as unknown as ChannelDTO
  },
  delete: async (uuid: string) => {
    await generatedDeleteChannel({ ...generatedApiOptions, path: { uuid } })
  },
  start: async (uuid: string) => {
    const response = await generatedStartChannel({ ...generatedApiOptions, path: { uuid } })
    return response.data as unknown as ChannelDTO
  },
  stop: async (uuid: string) => {
    const response = await generatedStopChannel({ ...generatedApiOptions, path: { uuid } })
    return response.data as unknown as ChannelDTO
  },
}

// ── Events ───────────────────────────────────────────────────────────────────

export interface EventHistoryQuery {
  channel?: string
  protocol?: string
  type?: string
  since?: number
}

export const eventsApi = {
  getAll: async (query: EventHistoryQuery = {}) => {
    const response = await generatedGetEvents({
      ...generatedApiOptions,
      query: buildEventHistoryQuery(query),
    })
    return response.data as DecodeEventDTO[]
  },
}

export const tunersApi = {
  getAll: async () => {
    const response = await generatedGetAllTuners({ ...generatedApiOptions })
    return response.data as TunerDTO[]
  },
  getById: async (id: string) => {
    const response = await generatedGetTuner({ ...generatedApiOptions, path: { id } })
    return response.data as TunerDTO
  },
  setFrequency: async (id: string, frequencyHz: number) => {
    const response = await generatedSetFrequency({ ...generatedApiOptions, body: { tunerId: id, frequencyHz } })
    return response.data as TunerDTO
  },
  setEnabled: async (id: string, enabled: boolean) => {
    const response = await generatedSetEnabled({ ...generatedApiOptions, path: { id }, body: { enabled } })
    return response.data as TunerDTO
  },
  update: async (id: string, req: Partial<TunerDTO>) => {
    const response = await generatedUpdateTuner({ ...generatedApiOptions, path: { id }, body: req as unknown as TunerDto })
    return response.data as TunerDTO
  },
  addRecordingTuner: async (recordingPath: string, centerFrequencyHz?: number) => {
    const response = await generatedAddRecordingTuner({
      ...generatedApiOptions,
      body: { recordingPath, centerFrequencyHz } as unknown as AddRecordingRequest,
    })
    return response.data as TunerDTO
  },
  removeRecordingTuner: async (id: string) => {
    await generatedRemoveRecordingTuner({ ...generatedApiOptions, path: { id } })
  },
}

// ── Channel Maps ──────────────────────────────────────────────────────────────

export interface ChannelMapRangeDTO {
  first: number
  last: number
  baseFrequencyHz: number
  stepSizeHz: number
}

export interface ChannelMapDTO {
  id: string
  name: string
  ranges: ChannelMapRangeDTO[]
}

export type ChannelMapRequest = Omit<ChannelMapDTO, 'id'>

export const channelMapsApi = {
  getAll: () => apiClient.get<ChannelMapDTO[]>('/channel-maps').then(r => r.data),
  getById: (id: string) => apiClient.get<ChannelMapDTO>(`/channel-maps/${encodeURIComponent(id)}`).then(r => r.data),
  create: (req: ChannelMapRequest) =>
    apiClient.post<ChannelMapDTO>('/channel-maps', req).then(r => r.data),
  update: (id: string, req: ChannelMapRequest) =>
    apiClient.put<ChannelMapDTO>(`/channel-maps/${encodeURIComponent(id)}`, req).then(r => r.data),
  delete: (id: string) => apiClient.delete(`/channel-maps/${encodeURIComponent(id)}`),
}

// ── Preferences ───────────────────────────────────────────────────────────────

export const preferencesApi = {
  getCategories: () => apiClient.get<string[]>('/preferences').then(r => r.data),
  get: (category: string) =>
    apiClient.get<Record<string, unknown>>(`/preferences/${category}`).then(r => r.data),
  update: (category: string, updates: Record<string, unknown>) =>
    apiClient.put<Record<string, unknown>>(`/preferences/${category}`, { updates }).then(r => r.data),
}

// ── Broadcasts ────────────────────────────────────────────────────────────────

export interface BroadcastStateDTO {
  id: string
  name: string
  type: string
  enabled: boolean
  state: string
  lastBadState: string | null
  queueSize: number
  streamedCount: number
  agedOffCount: number
  errorCount: number
}

export interface BroadcastConfigDTO {
  id: string
  name: string
  type: string
  host: string | null
  port: number | null
  enabled: boolean
  apiKey?: string | null
  systemId?: number | null
  mountPoint?: string | null
  password?: string | null
  genre?: string | null
  description?: string | null
  bitRate?: number | null
  feedId?: number | null
  systemName?: string | null
  streamId?: number | null
  userId?: string | null
  aliasListNames?: string[] | null
}

export interface BroadcastRequest {
  name: string
  type: string
  host: string | null
  port: number | null
  enabled: boolean
  apiKey?: string | null
  systemId?: number | null
  mountPoint?: string | null
  password?: string | null
  genre?: string | null
  description?: string | null
  bitRate?: number | null
  feedId?: number | null
  systemName?: string | null
  streamId?: number | null
  userId?: string | null
}

export const broadcastsApi = {
  getAll: async () => {
    const response = await generatedGetAllBroadcastConfigs({ ...generatedApiOptions })
    return response.data as BroadcastConfigDTO[]
  },
  getTypes: async () => {
    const response = await generatedGetBroadcastTypes({ ...generatedApiOptions })
    return response.data as string[]
  },
  getById: async (id: string) => {
    const response = await generatedGetBroadcastConfig({ ...generatedApiOptions, path: { id } })
    return response.data as BroadcastConfigDTO
  },
  create: async (req: BroadcastRequest) => {
    const response = await generatedCreateBroadcastConfig({ ...generatedApiOptions, body: req as unknown as BroadcastConfigDtoWritable })
    return response.data as BroadcastConfigDTO
  },
  update: async (id: string, req: BroadcastRequest) => {
    const response = await generatedUpdateBroadcastConfig({ ...generatedApiOptions, path: { id }, body: req as unknown as BroadcastConfigDtoWritable })
    return response.data as BroadcastConfigDTO
  },
  delete: async (id: string) => {
    await generatedDeleteBroadcastConfig({ ...generatedApiOptions, path: { id } })
  },
  getAliasLists: async (id: string) => {
    const response = await generatedGetBroadcastAliasLists({ ...generatedApiOptions, path: { id } })
    return response.data as string[]
  },
  setAliasLists: async (id: string, aliasListNames: string[]) => {
    const response = await generatedSetAliasLists({ ...generatedApiOptions, path: { id }, body: { aliasListNames } })
    return response.data as string[]
  },
}

export interface PlaylistFileDTO {
  name: string
  path: string
  active: boolean
}

export const playlistsApi = {
  getAll: async () => {
    const response = await generatedGetPlaylists({ ...generatedApiOptions })
    return response.data as PlaylistFileDTO[]
  },
  getActive: async () => {
    const response = await generatedGetActivePlaylist({ ...generatedApiOptions })
    return response.data as PlaylistFileDTO
  },
  switchActive: async (name: string) => {
    const response = await generatedSwitchActivePlaylist({ ...generatedApiOptions, body: { name } })
    return response.data as PlaylistFileDTO
  },
  create: async (name: string) => {
    const response = await generatedCreatePlaylist({ ...generatedApiOptions, body: { name } })
    return response.data as PlaylistFileDTO
  },
  clone: async (name: string, sourceName?: string) => {
    const response = await generatedClonePlaylist({ ...generatedApiOptions, body: sourceName ? { name, sourceName } : { name } })
    return response.data as PlaylistFileDTO
  },
  register: async (path: string) => {
    const response = await generatedRegisterPlaylist({ ...generatedApiOptions, body: { path } })
    return response.data as PlaylistFileDTO
  },
  removeKnown: async (name: string) => {
    await generatedRemoveKnownPlaylist({ ...generatedApiOptions, path: { name } })
  },
  delete: async (name: string) => {
    await generatedDeletePlaylist({ ...generatedApiOptions, path: { name } })
  },
}

export interface IconDTO {
  name: string
  path: string
  defaultIcon: boolean
  standardIcon: boolean
}

export interface CreateIconRequest {
  name: string
  file: File
  setAsDefault?: boolean
}

export interface UpdateIconRequest {
  newName?: string
  file?: File
}

export const iconsApi = {
  getAll: () => apiClient.get<IconDTO[]>('/icons').then(r => r.data),
  getDefault: () => apiClient.get<IconDTO>('/icons/default').then(r => r.data),
  getImage: (name: string) =>
    apiClient.get<Blob>(`/icons/${encodeURIComponent(name)}/image`, { responseType: 'blob' }).then(r => r.data),
  create: ({ name, file, setAsDefault = false }: CreateIconRequest) => {
    const formData = new FormData()
    formData.set('name', name)
    formData.set('file', file)
    if (setAsDefault) {
      formData.set('setAsDefault', 'true')
    }

    return apiClient.post<IconDTO>('/icons', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    }).then(r => r.data)
  },
  update: (name: string, { newName, file }: UpdateIconRequest) => {
    const formData = new FormData()
    if (newName?.trim()) {
      formData.set('newName', newName.trim())
    }
    if (file) {
      formData.set('file', file)
    }

    return apiClient.put<IconDTO>(`/icons/${encodeURIComponent(name)}`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    }).then(r => r.data)
  },
  setDefault: (name: string) =>
    apiClient.put<IconDTO>(`/icons/${encodeURIComponent(name)}/default`).then(r => r.data),
  delete: (name: string) =>
    apiClient.delete(`/icons/${encodeURIComponent(name)}`),
}

export interface AliasIdentifierDTO {
  type: string
  protocol: string | null
  value: number | null
  minValue: number | null
  maxValue: number | null
  wacn: number | null
  system: number | null
  status: number | null
  channelName: string | null
  priority: number | null
  esn: string | null
  dcsCode: string | null
  loJackId: string | null
  loJackFunction: string | null
  displayValue: string | null
}

export interface AliasActionDTO {
  type: string
  path: string | null
  script: string | null
}

export interface AliasDTO {
  uuid: string | null
  name: string
  aliasListName: string | null
  group: string | null
  colorHex: string | null
  iconName: string | null
  recordable: boolean
  streamable: boolean
  priority: number
  identifiers: AliasIdentifierDTO[]
  actions: AliasActionDTO[]
}

export interface AliasRequest {
  name?: string
  aliasListName?: string
  group?: string
  colorHex?: string
  iconName?: string
  recordable?: boolean
  priority?: number
  identifiers?: AliasIdentifierDTO[]
  actions?: AliasActionDTO[]
}

export const aliasesApi = {
  getAll: async () => {
    const response = await generatedGetAllAliases({ ...generatedApiOptions })
    return response.data as AliasDTO[]
  },
  getLists: async () => {
    const response = await generatedGetAliasListNames({ ...generatedApiOptions })
    return response.data as string[]
  },
  getByList: async (name: string) => {
    const response = await generatedGetAliasesByList({ ...generatedApiOptions, path: { name } })
    return response.data as AliasDTO[]
  },
  create: async (req: AliasRequest) => {
    const response = await generatedCreateAlias({ ...generatedApiOptions, body: req as unknown as AliasRequestDto })
    return response.data as AliasDTO
  },
  update: async (uuid: string, req: AliasRequest) => {
    const response = await generatedUpdateAlias({ ...generatedApiOptions, path: { uuid }, body: req as unknown as AliasRequestDto })
    return response.data as AliasDTO
  },
  delete: async (uuid: string) => {
    await generatedDeleteAlias({ ...generatedApiOptions, path: { uuid } })
  },
  createList: async (name: string) => {
    await generatedCreateAliasList({ ...generatedApiOptions, body: { name } })
  },
  renameList: async (oldName: string, newName: string) => {
    await generatedRenameAliasList({ ...generatedApiOptions, path: { name: oldName }, body: { name: newName } })
  },
  deleteList: async (name: string) => {
    await generatedDeleteAliasList({ ...generatedApiOptions, path: { name } })
  },
}

export interface RadioReferenceLoginStatusDTO {
  userName: string | null
  accountExpires: string | null
  loginStatus: string
  available: boolean
  premiumAccount: boolean
  hasStoredCredentials: boolean
  storeCredentials: boolean
  encryptedTalkgroupsDoNotMonitor: boolean
}

export interface RadioReferenceLocationDTO {
  id: number
  name: string
}

export interface RadioReferenceSystemSummaryDTO {
  systemId: number
  name: string | null
  type: string | null
  flavor: string | null
  voice: string | null
  supported: boolean
}

export interface RadioReferenceSiteFrequencyDTO {
  frequencyHz: number
  logicalChannelNumber: number
  channelId: string | null
  use: string | null
  control: boolean
  alternate: boolean
}

export interface RadioReferenceSiteDTO {
  siteId: number
  description: string | null
  countyName: string | null
  systemFormatted: string | null
  rfssFormatted: string | null
  siteFormatted: string | null
  modulation: string | null
  simulcast: boolean
  frequencies: RadioReferenceSiteFrequencyDTO[]
}

export interface RadioReferenceTalkgroupCategoryDTO {
  talkgroupCategoryId: number
  name: string | null
}

export interface RadioReferenceTalkgroupDTO {
  talkgroupId: number
  formattedValue: string | null
  alphaTag: string | null
  description: string | null
  mode: string | null
  encryption: string | null
  categoryId: number | null
  categoryName: string | null
  aliased: boolean
  tags: string[]
}

export interface RadioReferenceSystemDetailsDTO {
  systemId: number
  name: string | null
  type: string | null
  flavor: string | null
  voice: string | null
  supported: boolean
  hybridMotorolaP25: boolean
  ltr: boolean
  sites: RadioReferenceSiteDTO[]
  talkgroupCategories: RadioReferenceTalkgroupCategoryDTO[]
  talkgroups: RadioReferenceTalkgroupDTO[]
}

export interface RadioReferenceBrowserDTO {
  status: RadioReferenceLoginStatusDTO
  systemScope: string
  selectedCountryId: number | null
  selectedStateId: number | null
  selectedCountyId: number | null
  selectedSystemId: number | null
  countries: RadioReferenceLocationDTO[]
  states: RadioReferenceLocationDTO[]
  counties: RadioReferenceLocationDTO[]
  systems: RadioReferenceSystemSummaryDTO[]
  selectedSystem: RadioReferenceSystemDetailsDTO | null
}

export interface RadioReferenceLoginRequest {
  username: string
  password: string
  storeCredentials: boolean
}

export interface RadioReferenceBrowseParams {
  countryId?: number
  stateId?: number
  countyId?: number
  systemId?: number
}

export interface RadioReferenceImportRequest {
  countryId?: number
  stateId?: number
  countyId?: number
  systemId: number
  aliasListName: string
  siteIds: number[]
  talkgroupIds: number[]
  importChannels: boolean
  importTalkgroups: boolean
  channelMode?: string
  channelGrouping?: string
  markEncryptedTalkgroupsDoNotMonitor: boolean
}

export interface RadioReferenceImportResultDTO {
  channelsCreated: number
  channelsSkipped: number
  aliasesCreated: number
  aliasesSkipped: number
  warnings: string[]
}

export const radioReferenceApi = {
  login: (req: RadioReferenceLoginRequest) =>
    apiClient.post<RadioReferenceLoginStatusDTO>('/integrations/radioreference/login', req).then(r => r.data),
  getSystems: (params: RadioReferenceBrowseParams = {}) =>
    apiClient.get<RadioReferenceBrowserDTO>('/integrations/radioreference/systems', { params }).then(r => r.data),
  importSystem: (req: RadioReferenceImportRequest) =>
    apiClient.post<RadioReferenceImportResultDTO>('/integrations/radioreference/import', req).then(r => r.data),
}

// ── Real-time STOMP DTOs ──────────────────────────────────────────────────────

/** Published to /topic/events as an array (batched). */
export interface DecodeEventDTO {
  channelUuid: string | null
  channelName: string | null
  frequencyHz: number | null
  timeStart: number
  timeEnd: number
  duration: number
  eventType: string | null
  protocol: string | null
  from: string | null
  to: string | null
  details: string | null
  timeslot: number | null
}

/** Published to /topic/calls. */
export interface CallDTO {
  channelUuid: string | null
  channelName: string | null
  event: string
  eventType: string | null
  protocol: string | null
  from: string | null
  to: string | null
  details: string | null
  frequencyHz: number | null
  timeStart: number
  timeEnd: number
  duration: number
  timeslot: number | null
}

export interface MessageHistoryDTO {
  timestamp: number
  protocol: string | null
  valid: boolean
  timeslot: number
  summary: string
  identifiers: string[]
}

/** Published to /topic/channels/signal, one per active channel per cycle. */
export interface SignalQualityDTO {
  channelUuid: string
  powerDb: number
  peakPowerDb: number
  squelchThresholdDb: number
  squelchAutoTrack: boolean
  timestampMs: number
}

/** Published to /topic/channels/state on every channel event. */
export interface ChannelStateDTO {
  id?: string | number
  uuid: string | null
  name: string
  processing: boolean
  /** ChannelEvent.Event enum name, e.g. NOTIFICATION_PROCESSING_START */
  event: string
}

// ── Audio ─────────────────────────────────────────────────────────────────────

export interface AudioDeviceDTO {
  id: string
  name: string
  description: string
  active: boolean
}

export interface AudioTestToneRequest {
  tone: 'PLAYBACK' | 'START' | 'DROP'
  frequency?: string
  volume?: string
}

export const audioApi = {
  getDevices: () =>
    apiClient.get<AudioDeviceDTO[]>('/audio/devices').then(r => r.data),
  getActiveDevice: () =>
    apiClient.get<AudioDeviceDTO>('/audio/devices/active').then(r => r.data),
  setActiveDevice: (name: string) =>
    apiClient.put<AudioDeviceDTO>('/audio/devices/active', { name }).then(r => r.data),
  playTestTone: (request: AudioTestToneRequest) =>
    apiClient.post('/audio/test-tone', request).then(() => undefined),
  /** Build the streaming URL (no fetch needed — used as audio src for MediaSource feed). */
  streamUrl: (channelUuid: string | null) =>
    channelUuid ? `/api/v1/audio/stream/${channelUuid}` : '/api/v1/audio/stream/all',
}

// ── Recordings ────────────────────────────────────────────────────────────────

export interface RecordingDTO {
  fileName: string
  sizeBytes: number
  lastModifiedMs: number
}

export interface DecodedMessageDTO {
  protocol: string
  timestampMs: number
  valid: boolean
  summary: string
}

export const recordingsApi = {
  getAll: async () => {
    const response = await generatedListRecordings({ ...generatedApiOptions })
    return response.data as RecordingDTO[]
  },
  downloadUrl: (fileName: string) => `/api/v1/recordings/${encodeURIComponent(fileName)}`,
  download: async (fileName: string): Promise<void> => {
    const response = await apiClient.get<Blob>(`/recordings/${encodeURIComponent(fileName)}`, { responseType: 'blob' })
    const url = URL.createObjectURL(response.data)
    let revokeTimer: number | null = null
    const cleanup = () => {
      if (revokeTimer !== null) {
        window.clearTimeout(revokeTimer)
        revokeTimer = null
      }
      window.removeEventListener('unload', cleanup)
      URL.revokeObjectURL(url)
    }

    window.addEventListener('unload', cleanup, { once: true })
    const a = document.createElement('a')
    a.href = url
    a.download = fileName
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    revokeTimer = window.setTimeout(cleanup, 30_000)
  },
  delete: async (fileName: string) => {
    await generatedDeleteRecording({ ...generatedApiOptions, path: { fileName } })
  },
  decode: async (file: File, protocol: string) => {
    const response = await generatedDecode({ ...generatedApiOptions, query: { protocol }, body: { file } })
    return response.data as DecodedMessageDTO[]
  },
}

// ── Diagnostics ───────────────────────────────────────────────────────────────

export const diagnosticsApi = {
  downloadProcessingReport: () =>
    apiClient.get<Blob>('/diagnostics/reports/processing', { responseType: 'blob' }).then(r => r.data),
  downloadThreadDump: () =>
    apiClient.get<Blob>('/diagnostics/reports/thread-dump', { responseType: 'blob' }).then(r => r.data),
  getLogs: async (lines = 200, filter?: string) => {
    const response = await generatedGetLogs({
      ...generatedApiOptions,
      query: { lines, ...(filter ? { filter } : {}) },
    })

    return response.data as string[]
  },
}

// ── JMBE (extended) ───────────────────────────────────────────────────────────

export interface JmbeStatusDTO {
  installed: boolean
  version: string | null
  libraryPath: string | null
  building: boolean
  buildProgress: number
  buildLog: string | null
  buildError: string | null
  latestVersion: string | null
}

export interface JmbeReleaseDTO {
  version: string
  htmlUrl: string
}

export const jmbeApi = {
  getStatus: async () => {
    const response = await generatedGetJmbeStatus(generatedApiOptions)
    return response.data as JmbeStatusDTO
  },
  setPath: async (path: string) => {
    const response = await generatedSetPath({
      ...generatedApiOptions,
      body: { path },
    })
    return response.data as JmbeStatusDTO
  },
  getLatestRelease: async () => {
    const response = await generatedGetLatestRelease(generatedApiOptions)
    return response.data as unknown as JmbeReleaseDTO
  },
  startDownload: async () => {
    const response = await generatedJmbeStartDownload(generatedApiOptions)
    return response.data as JmbeStatusDTO
  },
}

// ── Calibration ───────────────────────────────────────────────────────────────

export interface CalibrationStatusDTO {
  vectorEnabled: boolean
  hideDialog: boolean
  running: boolean
  pendingCount: number
  totalCount: number
  currentCalibration: string | null
  percentComplete: number
}

export const calibrationApi = {
  getStatus: async () => {
    const response = await generatedGetCalibrationStatus(generatedApiOptions)
    return response.data as CalibrationStatusDTO
  },
  run: async () => {
    const response = await generatedCalibrationRun(generatedApiOptions)
    return response.data as CalibrationStatusDTO
  },
  reset: async () => {
    const response = await generatedCalibrationReset(generatedApiOptions)
    return response.data as CalibrationStatusDTO
  },
  updatePreferences: async (prefs: { vectorEnabled?: boolean; hideDialog?: boolean }) => {
    const response = await generatedUpdateCalibrationPreferences({
      ...generatedApiOptions,
      body: prefs,
    })

    return response.data as CalibrationStatusDTO
  },
}

// ── Spectrum ───────────────────────────────────────────────────────────────────

export interface TunerSpectralInfoDTO {
  tunerId: string
  tunerName: string
  centerFrequencyHz: number
  sampleRateHz: number
  binCount: number
  frameRate: number
}

export const spectrumApi = {
  listTuners: () =>
    apiClient.get<TunerSpectralInfoDTO[]>('/spectrum').then((r) => r.data),
  getTuner: (tunerId: string) =>
    apiClient.get<TunerSpectralInfoDTO>(`/spectrum/${encodeURIComponent(tunerId)}`).then((r) => r.data),
}
