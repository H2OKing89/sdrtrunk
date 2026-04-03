import { create } from 'zustand'
import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

interface StompState {
  client: Client | null
  connected: boolean
  generation: number
  connect: () => void
  disconnect: () => void
}

export const useStompStore = create<StompState>((set, get) => ({
  client: null,
  connected: false,
  generation: 0,

  connect: () => {
    if (get().client) return
    const generation = get().generation + 1
    const client = new Client({
      webSocketFactory: () => new SockJS('/ws/stomp'),
      reconnectDelay: 5_000,
      onConnect: () => {
        if (get().client === client && get().generation === generation) {
          set({ connected: true })
        }
      },
      onDisconnect: () => {
        if (get().client === client && get().generation === generation) {
          set({ connected: false })
        }
      },
      onStompError: () => {
        if (get().client === client && get().generation === generation) {
          set({ connected: false })
        }
      },
    })
    set({ client, connected: false, generation })
    client.activate()
  },

  disconnect: () => {
    const client = get().client
    if (client) {
      const generation = get().generation + 1
      set({ client: null, connected: false, generation })
      client.deactivate().catch(err => console.warn('STOMP deactivate error:', err))
      return
    }
    set({ connected: false })
  },
}))
