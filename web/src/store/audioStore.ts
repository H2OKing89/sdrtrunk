import { create } from 'zustand'
import { type AudioDeviceDTO } from '../api/client'

export type AudioStreamStatus = 'idle' | 'connecting' | 'connected' | 'reconnecting' | 'error'

interface AudioState {
  /** Channel UUID to stream. {@code null} = stream all channels. {@code undefined} = not playing. */
  channelUuid: string | null | undefined
  playing: boolean
  volume: number    // 0–1
  muted: boolean
  devices: AudioDeviceDTO[]
  streamStatus: AudioStreamStatus
  streamError: string | null

  play: (channelUuid: string | null) => void
  stop: () => void
  setVolume: (v: number) => void
  setMuted: (m: boolean) => void
  setDevices: (d: AudioDeviceDTO[]) => void
  setStreamState: (status: AudioStreamStatus, error?: string | null) => void
}

export const useAudioStore = create<AudioState>((set) => ({
  channelUuid: undefined,
  playing: false,
  volume: 0.8,
  muted: false,
  devices: [],
  streamStatus: 'idle',
  streamError: null,

  play: (channelUuid) => set({ channelUuid, playing: true, streamStatus: 'connecting', streamError: null }),
  stop: () => set({ playing: false, channelUuid: undefined, streamStatus: 'idle', streamError: null }),
  setVolume: (v) => set({ volume: Math.max(0, Math.min(1, v)) }),
  setMuted: (m) => set({ muted: m }),
  setDevices: (d) => set({ devices: d }),
  setStreamState: (status, error = null) => set({ streamStatus: status, streamError: error }),
}))
