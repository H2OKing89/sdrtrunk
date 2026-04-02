import { create } from 'zustand'
import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

interface StompState {
  client: Client | null
  connected: boolean
  connect: () => void
  disconnect: () => void
}

export const useStompStore = create<StompState>((set, get) => ({
  client: null,
  connected: false,

  connect: () => {
    if (get().client) return
    const client = new Client({
      webSocketFactory: () => new SockJS('/ws/stomp'),
      reconnectDelay: 5_000,
      onConnect: () => set({ connected: true }),
      onDisconnect: () => set({ connected: false }),
      onStompError: () => set({ connected: false }),
    })
    client.activate()
    set({ client })
  },

  disconnect: () => {
    const client = get().client
    if (client) {
      client.deactivate().catch(err => console.warn('STOMP deactivate error:', err))
    }
    set({ client: null, connected: false })
  },
}))
