import { startTransition, useState } from 'react'
import type { SystemStatusDTO } from '../api/client'
import { useStompSubscription } from './useStompSubscription'

/**
 * Subscribes to /topic/system/status and returns the latest status snapshot.
 * Falls back to the provided seed value until the first STOMP update arrives.
 */
export function useSystemStatus(
  seed: SystemStatusDTO | null = null,
): SystemStatusDTO | null {
  const [liveStatus, setLiveStatus] = useState<SystemStatusDTO | null>(null)

  useStompSubscription('/topic/system/status', msg => {
    try {
      const parsed = JSON.parse(msg.body) as SystemStatusDTO
      startTransition(() => setLiveStatus(parsed))
    } catch {
      console.warn('useSystemStatus: malformed payload on /topic/system/status', msg.body)
    }
  })

  return liveStatus ?? seed
}
