import { create } from 'zustand'

export interface SpectrumFrame {
  centerFrequencyHz: number
  sampleRateHz: number
  bins: Float32Array
}

export interface SpectrumMeta {
  tunerId: string
  tunerName: string
  centerFrequencyHz: number
  sampleRateHz: number
  binCount: number
  frameRate: number
}

type ConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'error' | 'failed' // 'error' is retryable/transient; 'failed' is terminal until manual intervention.

interface SpectrumState {
  activeTunerId: string | null
  status: ConnectionStatus
  error: string | undefined
  meta: SpectrumMeta | null
  latestFrame: SpectrumFrame | null

  setActiveTunerId: (id: string | null) => void
  setStatus: (status: ConnectionStatus, error?: string) => void
  setMeta: (meta: SpectrumMeta) => void
  setLatestFrame: (frame: SpectrumFrame) => void
  reset: () => void
}

export const useSpectrumStore = create<SpectrumState>((set) => ({
  activeTunerId: null,
  status: 'disconnected',
  error: undefined,
  meta: null,
  latestFrame: null,

  setActiveTunerId: (id) => set((state) => {
    if (state.activeTunerId === id) {
      return { activeTunerId: id }
    }

    return {
      activeTunerId: id,
      meta: null,
      latestFrame: null,
    }
  }),

  setStatus: (status, error = undefined) => set({ status, error }),

  setMeta: (meta) => set({ meta }),

  setLatestFrame: (frame) => set({ latestFrame: frame }),

  reset: () =>
    set({
      activeTunerId: null,
      status: 'disconnected',
      error: undefined,
      meta: null,
      latestFrame: null,
    }),
}))
