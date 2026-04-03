import { create } from 'zustand'
import { type AudioDeviceDTO } from '../api/client'

interface AudioState {
  /** Channel UUID to stream. {@code null} = stream all channels. {@code undefined} = not playing. */
  channelUuid: string | null | undefined
  playing: boolean
  volume: number    // 0–1
  muted: boolean
  devices: AudioDeviceDTO[]

  play: (channelUuid: string | null) => void
  stop: () => void
  setVolume: (v: number) => void
  setMuted: (m: boolean) => void
  setDevices: (d: AudioDeviceDTO[]) => void
}

export const useAudioStore = create<AudioState>((set) => ({
  channelUuid: undefined,
  playing: false,
  volume: 0.8,
  muted: false,
  devices: [],

  play: (channelUuid) => set({ channelUuid, playing: true }),
  stop: () => set({ playing: false, channelUuid: undefined }),
  setVolume: (v) => set({ volume: Math.max(0, Math.min(1, v)) }),
  setMuted: (m) => set({ muted: m }),
  setDevices: (d) => set({ devices: d }),
}))
