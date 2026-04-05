import { create } from 'zustand'
import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import { useAuthStore } from './authStore'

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
      connectHeaders: {},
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

    client.beforeConnect = async () => {
      const accessToken = useAuthStore.getState().accessToken
      client.connectHeaders = accessToken
        ? { Authorization: `Bearer ${accessToken}` }
        : {}
    }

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
