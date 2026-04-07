import { startTransition, useState } from 'react'
import type { SystemStatusDTO } from '../api/client'
import { useStompSubscription } from './useStompSubscription'

/** Duck-typing guard for SystemStatusDTO — validates required numeric fields. */
export function isSystemStatusDTO(obj: unknown): obj is SystemStatusDTO {
  if (typeof obj !== 'object' || obj === null) return false
  const o = obj as Record<string, unknown>
  return (
    typeof o['uptimeSeconds'] === 'number' &&
    typeof o['cpuPercent'] === 'number' &&
    typeof o['heapUsedMb'] === 'number' &&
    typeof o['heapTotalMb'] === 'number' &&
    typeof o['threadCount'] === 'number' &&
    typeof o['activeChannels'] === 'number' &&
    typeof o['activeTuners'] === 'number'
  )
}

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
      const parsed: unknown = JSON.parse(msg.body)
      if (!isSystemStatusDTO(parsed)) {
        console.warn('useSystemStatus: payload failed DTO validation on /topic/system/status', parsed)
        return
      }
      startTransition(() => setLiveStatus(parsed))
    } catch {
      console.warn('useSystemStatus: malformed payload on /topic/system/status', msg.body)
    }
  })

  return liveStatus ?? seed
}
