import { startTransition, useState } from 'react'
import type { DecodeEventDTO } from '../api/client'
import { stampEvents, type StableEvent } from '../utils/stableEvents'
import { useStompSubscription } from './useStompSubscription'

/**
 * Subscribes to a STOMP topic emitting DecodeEventDTO messages and accumulates
 * them into a stable, de-duplicated list (newest first).
 *
 * Handles both array payloads (global /topic/events) and single-object payloads
 * (per-channel /topic/events/{uuid}).
 *
 * @param topic      STOMP destination, e.g. "/topic/events"
 * @param maxEvents  Maximum number of events to retain (default 200)
 * @param enabled    Set to false to pause the subscription without unmounting
 */
export function useLiveEvents(
  topic: string,
  maxEvents = 200,
  enabled = true,
): StableEvent[] {
  const [events, setEvents] = useState<StableEvent[]>([])

  useStompSubscription(
    topic,
    msg => {
      let batch: DecodeEventDTO[]
      try {
        const parsed: unknown = JSON.parse(msg.body)
        batch = Array.isArray(parsed)
          ? (parsed as DecodeEventDTO[])
          : [(parsed as DecodeEventDTO)]
      } catch {
        console.warn(`useLiveEvents: malformed payload on ${topic}`, msg.body)
        return
      }

      startTransition(() => {
        setEvents(prev => {
          const next = [...stampEvents(batch), ...prev]
          return next.length > maxEvents ? next.slice(0, maxEvents) : next
        })
      })
    },
    enabled,
  )

  return events
}
