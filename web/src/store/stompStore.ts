import { create } from 'zustand'
import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import { useAuthStore } from './authStore'

export const STOMP_HEARTBEAT_MS = 10_000

function isCurrentClient(state: StompState, client: Client, generation: number) {
  return state.client === client && state.generation === generation
}

interface StompState {
  client: Client | null
  connected: boolean
  connecting: boolean
  generation: number
  connect: () => void
  disconnectAsync: () => Promise<void>
  disconnect: () => void
}

export const useStompStore = create<StompState>((set, get) => ({
  client: null,
  connected: false,
  connecting: false,
  generation: 0,

  connect: () => {
    const state = get()
    if (state.client || state.connecting) return

    const generation = state.generation + 1
    const client = new Client({
      webSocketFactory: () => new SockJS('/ws/stomp'),
      reconnectDelay: 5_000,
      heartbeatIncoming: STOMP_HEARTBEAT_MS,
      heartbeatOutgoing: STOMP_HEARTBEAT_MS,
      connectHeaders: {},
      onConnect: () => {
        if (isCurrentClient(get(), client, generation)) {
          set({ connected: true, connecting: false })
        }
      },
      onDisconnect: () => {
        if (isCurrentClient(get(), client, generation)) {
          set({ connected: false, connecting: false })
        }
      },
      onStompError: () => {
        if (isCurrentClient(get(), client, generation)) {
          set({ connected: false, connecting: false })
        }
      },
      onWebSocketClose: () => {
        if (isCurrentClient(get(), client, generation)) {
          set({ connected: false, connecting: false })
        }
      },
      onWebSocketError: () => {
        if (isCurrentClient(get(), client, generation)) {
          set({ connected: false, connecting: false })
        }
      },
    })

    client.beforeConnect = async () => {
      const accessToken = useAuthStore.getState().accessToken
      client.connectHeaders = accessToken
        ? { Authorization: `Bearer ${accessToken}` }
        : {}
    }

    set({ client, connected: false, connecting: true, generation })

    try {
      client.activate()
    } catch (error) {
      set((currentState) => (
        isCurrentClient(currentState, client, generation)
          ? { client: null, connected: false, connecting: false, generation }
          : {}
      ))
      console.warn('STOMP activate error:', error)
    }
  },

  disconnectAsync: async () => {
    const client = get().client
    if (client) {
      const generation = get().generation + 1
      set({ client: null, connected: false, connecting: false, generation })
      await client.deactivate()
      return
    }
    set({ connected: false, connecting: false })
  },

  disconnect: () => {
    void get().disconnectAsync().catch(err => console.warn('STOMP deactivate error:', err))
  },
}))
