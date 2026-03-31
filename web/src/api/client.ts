import axios from 'axios'
import { useAuthStore } from '../store/authStore'

export const apiClient = axios.create({
  baseURL: '/api/v1',
  headers: { 'Content-Type': 'application/json' },
})

// Attach Basic auth header from in-memory store on every request
apiClient.interceptors.request.use((config) => {
  const credentials = useAuthStore.getState().credentials
  if (credentials) {
    config.headers['Authorization'] = `Basic ${credentials}`
  }
  return config
})

// On 401, clear auth state so the login screen reappears
apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      useAuthStore.getState().logout()
    }
    return Promise.reject(error)
  },
)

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
}

export interface ChannelRequest {
  name?: string
  system?: string
  site?: string
  aliasListName?: string
  frequencyHz?: number
}

export interface TunerDTO {
  id: string
  type: string
  name: string
  centerFrequencyHz: number
  sampleRate: number
  enabled: boolean
  status: string
}

export const systemApi = {
  getStatus: () => apiClient.get<SystemStatusDTO>('/system/status').then(r => r.data),
  getInfo: () => apiClient.get<SystemInfoDTO>('/system/info').then(r => r.data),
}

export const channelsApi = {
  getAll: () => apiClient.get<ChannelDTO[]>('/channels').then(r => r.data),
  getActive: () => apiClient.get<ChannelDTO[]>('/channels/active').then(r => r.data),
  getById: (id: number) => apiClient.get<ChannelDTO>(`/channels/${id}`).then(r => r.data),
  create: (req: ChannelRequest) =>
    apiClient.post<ChannelDTO>('/channels', req).then(r => r.data),
  update: (uuid: string, req: ChannelRequest) =>
    apiClient.put<ChannelDTO>(`/channels/${uuid}`, req).then(r => r.data),
  delete: (uuid: string) => apiClient.delete(`/channels/${uuid}`),
  start: (uuid: string) => apiClient.post<ChannelDTO>(`/channels/${uuid}/start`).then(r => r.data),
  stop: (uuid: string) => apiClient.post<ChannelDTO>(`/channels/${uuid}/stop`).then(r => r.data),
}

export const tunersApi = {
  getAll: () => apiClient.get<TunerDTO[]>('/tuners').then(r => r.data),
  getById: (id: string) => apiClient.get<TunerDTO>(`/tuners/${id}`).then(r => r.data),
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
  identifiers: string[]
}

export interface AliasRequest {
  name?: string
  aliasListName?: string
  group?: string
  colorHex?: string
}

export const aliasesApi = {
  getAll: () => apiClient.get<AliasDTO[]>('/aliases').then(r => r.data),
  getLists: () => apiClient.get<string[]>('/aliases/lists').then(r => r.data),
  getByList: (name: string) =>
    apiClient.get<AliasDTO[]>(`/aliases/lists/${encodeURIComponent(name)}`).then(r => r.data),
  create: (req: AliasRequest) =>
    apiClient.post<AliasDTO>('/aliases', req).then(r => r.data),
  update: (uuid: string, req: AliasRequest) =>
    apiClient.put<AliasDTO>(`/aliases/${uuid}`, req).then(r => r.data),
  delete: (uuid: string) => apiClient.delete(`/aliases/${uuid}`),
}
