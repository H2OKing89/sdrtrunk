import axios, { type AxiosInstance } from 'axios'
import {
  type AuthTokenDto,
  getEvents as generatedGetEvents,
  getInfo as generatedGetInfo,
  getLatestRelease as generatedGetLatestRelease,
  getLogs as generatedGetLogs,
  getPaths as generatedGetPaths,
  getResources as generatedGetResources,
  getStatus as generatedGetSystemStatus,
  getStatus1 as generatedGetJmbeStatus,
  getStatus2 as generatedGetCalibrationStatus,
  login1 as generatedLogin,
  logout as generatedLogout,
  queryToken as generatedQueryToken,
  refresh as generatedRefresh,
  reset as generatedCalibrationReset,
  run as generatedCalibrationRun,
  setPath as generatedSetPath,
  startDownload as generatedJmbeStartDownload,
  updateCalibrationPreferences as generatedUpdateCalibrationPreferences,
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
              useAuthStore.getState().setAccessToken(accessToken, expiresIn, refreshUsername ?? '')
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
}

export interface ChannelRequest {
  name?: string
  system?: string
  site?: string
  aliasListName?: string
  frequencyHz?: number
  decoderType?: string
  decoderConfig?: Record<string, unknown>
  auxiliaryDecoders?: string[]
  recordingTypes?: string[]
  eventLogTypes?: string[]
  autoStart?: boolean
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
  getAll: () => apiClient.get<ChannelDTO[]>('/channels').then(r => r.data),
  getActive: () => apiClient.get<ChannelDTO[]>('/channels/active').then(r => r.data),
  getTypeOptions: () => apiClient.get<ChannelTypeOptionsDTO>('/channels/type-options').then(r => r.data),
  getById: (id: number) => apiClient.get<ChannelDTO>(`/channels/${encodeURIComponent(String(id))}`).then(r => r.data),
  getByUuid: (uuid: string) => apiClient.get<ChannelDTO>(`/channels/uuid/${encodeURIComponent(uuid)}`).then(r => r.data),
  getDecoderDefaults: (decoderType: string) =>
    apiClient.get<Record<string, unknown>>(`/channels/decoder-defaults/${encodeURIComponent(decoderType)}`).then(r => r.data),
  getEventHistory: (uuid: string) =>
    apiClient.get<DecodeEventDTO[]>(`/channels/uuid/${encodeURIComponent(uuid)}/events`).then(r => r.data),
  getMessageHistory: (uuid: string) =>
    apiClient.get<MessageHistoryDTO[]>(`/channels/uuid/${encodeURIComponent(uuid)}/messages`).then(r => r.data),
  create: (req: ChannelRequest) =>
    apiClient.post<ChannelDTO>('/channels', req).then(r => r.data),
  update: (uuid: string, req: ChannelRequest) =>
    apiClient.put<ChannelDTO>(`/channels/${encodeURIComponent(uuid)}`, req).then(r => r.data),
  delete: (uuid: string) => apiClient.delete(`/channels/${encodeURIComponent(uuid)}`),
  start: (uuid: string) => apiClient.post<ChannelDTO>(`/channels/${encodeURIComponent(uuid)}/start`).then(r => r.data),
  stop: (uuid: string) => apiClient.post<ChannelDTO>(`/channels/${encodeURIComponent(uuid)}/stop`).then(r => r.data),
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
      query: {
        ...(query.channel !== undefined ? { channel: query.channel } : {}),
        ...(query.protocol !== undefined ? { protocol: query.protocol } : {}),
        ...(query.type !== undefined ? { type: query.type } : {}),
        ...(query.since !== undefined ? { since: query.since } : {}),
      },
    })
    return response.data as DecodeEventDTO[]
  },
}

export const tunersApi = {
  getAll: () => apiClient.get<TunerDTO[]>('/tuners').then(r => r.data),
  getById: (id: string) => apiClient.get<TunerDTO>(`/tuners/${encodeURIComponent(id)}`).then(r => r.data),
  setFrequency: (id: string, frequencyHz: number) =>
    apiClient.put<TunerDTO>('/tuners/frequency', { tunerId: id, frequencyHz }).then(r => r.data),
  setEnabled: (id: string, enabled: boolean) =>
    apiClient.put<TunerDTO>(`/tuners/${encodeURIComponent(id)}/enabled`, { enabled }).then(r => r.data),
  update: (id: string, req: Partial<TunerDTO>) =>
    apiClient.put<TunerDTO>(`/tuners/${encodeURIComponent(id)}`, req).then(r => r.data),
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
  getAll: () => apiClient.get<BroadcastConfigDTO[]>('/broadcasts').then(r => r.data),
  getTypes: () => apiClient.get<string[]>('/broadcasts/types').then(r => r.data),
  getById: (id: string) => apiClient.get<BroadcastConfigDTO>(`/broadcasts/${encodeURIComponent(id)}`).then(r => r.data),
  create: (req: BroadcastRequest) =>
    apiClient.post<BroadcastConfigDTO>('/broadcasts', req).then(r => r.data),
  update: (id: string, req: BroadcastRequest) =>
    apiClient.put<BroadcastConfigDTO>(`/broadcasts/${encodeURIComponent(id)}`, req).then(r => r.data),
  delete: (id: string) => apiClient.delete(`/broadcasts/${encodeURIComponent(id)}`),
  getAliasLists: (id: string) =>
    apiClient.get<string[]>(`/broadcasts/${encodeURIComponent(id)}/alias-lists`).then(r => r.data),
  setAliasLists: (id: string, aliasListNames: string[]) =>
    apiClient.put<string[]>(`/broadcasts/${encodeURIComponent(id)}/alias-lists`, { aliasListNames }).then(r => r.data),
}

export interface PlaylistFileDTO {
  name: string
  path: string
  active: boolean
}

export const playlistsApi = {
  getAll: () => apiClient.get<PlaylistFileDTO[]>('/playlists').then(r => r.data),
  getActive: () => apiClient.get<PlaylistFileDTO>('/playlists/active').then(r => r.data),
  switchActive: (name: string) =>
    apiClient.post<PlaylistFileDTO>('/playlists/active', { name }).then(r => r.data),
  create: (name: string) =>
    apiClient.post<PlaylistFileDTO>('/playlists', { name }).then(r => r.data),
  clone: (name: string, sourceName?: string) =>
    apiClient.post<PlaylistFileDTO>('/playlists/clone', sourceName ? { name, sourceName } : { name }).then(r => r.data),
  delete: (name: string) =>
    apiClient.delete(`/playlists/${encodeURIComponent(name)}`),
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
  identifiers?: AliasIdentifierDTO[]
}

export const aliasesApi = {
  getAll: () => apiClient.get<AliasDTO[]>('/aliases').then(r => r.data),
  getLists: () => apiClient.get<string[]>('/aliases/lists').then(r => r.data),
  getByList: (name: string) =>
    apiClient.get<AliasDTO[]>(`/aliases/lists/${encodeURIComponent(name)}`).then(r => r.data),
  create: (req: AliasRequest) =>
    apiClient.post<AliasDTO>('/aliases', req).then(r => r.data),
  update: (uuid: string, req: AliasRequest) =>
    apiClient.put<AliasDTO>(`/aliases/${encodeURIComponent(uuid)}`, req).then(r => r.data),
  delete: (uuid: string) => apiClient.delete(`/aliases/${encodeURIComponent(uuid)}`),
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

export interface BroadcastStateDTO {
  id: string
  name: string
  type: string
  enabled: boolean
  state: string | null
  lastBadState: string | null
  queueSize: number
  streamedCount: number
  agedOffCount: number
  errorCount: number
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

export const audioApi = {
  getDevices: () =>
    apiClient.get<AudioDeviceDTO[]>('/audio/devices').then(r => r.data),
  getActiveDevice: () =>
    apiClient.get<AudioDeviceDTO>('/audio/devices/active').then(r => r.data),
  setActiveDevice: (name: string) =>
    apiClient.put<AudioDeviceDTO>('/audio/devices/active', { name }).then(r => r.data),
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
  getAll: () => apiClient.get<RecordingDTO[]>('/recordings').then(r => r.data),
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
  delete: (fileName: string) => apiClient.delete(`/recordings/${encodeURIComponent(fileName)}`),
  decode: (file: File, protocol: string) => {
    const form = new FormData()
    form.append('file', file)
    form.append('protocol', protocol)
    return apiClient.post<DecodedMessageDTO[]>('/recordings/decode', form).then(r => r.data)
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
