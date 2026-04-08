import { startTransition, useState } from 'react'
import type { DecodeEventDTO } from '../api/client'
import { stampEvents, type StableEvent } from '../utils/stableEvents'
import { useStompSubscription } from './useStompSubscription'

function prependBounded(existing: StableEvent[], incoming: StableEvent[], maxEvents: number): StableEvent[] {
  if (maxEvents <= 0) {
    return []
  }

  if (incoming.length >= maxEvents) {
    return incoming.slice(0, maxEvents)
  }

  const next = incoming.slice(0, maxEvents)
  const remaining = Math.min(existing.length, maxEvents - next.length)

  for (let index = 0; index < remaining; index += 1) {
    next.push(existing[index])
  }

  return next
}

/** Duck-typing guard for DecodeEventDTO. Validates presence and types of required fields. */
export function isDecodeEventDTO(obj: unknown): obj is DecodeEventDTO {
  if (typeof obj !== 'object' || obj === null) return false
  const o = obj as Record<string, unknown>
  return (
    typeof o['timeStart'] === 'number' &&
    typeof o['timeEnd'] === 'number' &&
    typeof o['duration'] === 'number'
  )
}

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
        if (Array.isArray(parsed)) {
          const valid = parsed.filter(isDecodeEventDTO)
          if (valid.length < parsed.length) {
            console.warn(`useLiveEvents: ${parsed.length - valid.length} item(s) on ${topic} failed DTO validation and were dropped`)
          }
          if (valid.length === 0) return
          batch = valid
        } else {
          if (!isDecodeEventDTO(parsed)) {
            console.warn(`useLiveEvents: payload on ${topic} failed DTO validation`, parsed)
            return
          }
          batch = [parsed]
        }
      } catch {
        console.warn(`useLiveEvents: malformed payload on ${topic}`, msg.body)
        return
      }

      startTransition(() => {
        setEvents(prev => {
          const stamped = stampEvents(batch)
          return prependBounded(prev, stamped, maxEvents)
        })
      })
    },
    enabled,
  )

  return events
}
