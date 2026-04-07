import { create } from 'zustand'
import { persist } from 'zustand/middleware'

interface NotificationsState {
  /** Whether the user wants desktop call-start notifications. */
  enabled: boolean
  setEnabled: (enabled: boolean) => void
}

export const useNotificationsStore = create<NotificationsState>()(
  persist(
    (set) => ({
      enabled: false,
      setEnabled: (enabled) => set({ enabled }),
    }),
    { name: 'sdrtrunk-notifications' },
  ),
)
