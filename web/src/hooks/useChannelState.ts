import { startTransition, useEffect, useRef, useState } from 'react'
import type { ChannelStateDTO } from '../api/client'
import { useStompSubscription } from './useStompSubscription'

/**
 * Subscribes to /topic/channels/state and maintains a live map of currently
 * processing channels keyed by UUID.
 *
 * An optional initial snapshot (e.g. the REST /channels/active response
 * converted to ChannelStateDTO[]) is merged in once — only while the map is
 * still empty — so that the UI shows something before the first STOMP message
 * arrives.  Once STOMP has populated the map, the seed is ignored.
 */
export function useChannelState(
  seed: ChannelStateDTO[] = [],
): Map<string, ChannelStateDTO> {
  const [activeChannels, setActiveChannels] = useState<Map<string, ChannelStateDTO>>(new Map())
  // Prevents re-seeding on every render when callers pass an unmemoized seed array.
  const seededRef = useRef(false)

  useEffect(() => {
    if (seed.length === 0 || seededRef.current) return
    seededRef.current = true
    setActiveChannels(prev => {
      if (prev.size > 0) return prev
      const seeded = new Map<string, ChannelStateDTO>()
      for (const ch of seed) {
        if (ch.uuid) seeded.set(ch.uuid, ch)
      }
      return seeded
    })
  }, [seed])

  useStompSubscription('/topic/channels/state', msg => {
    let state: ChannelStateDTO
    try {
      state = JSON.parse(msg.body)
    } catch {
      console.warn('useChannelState: malformed payload on /topic/channels/state', msg.body)
      return
    }

    if (!state.uuid) return

    const uuid = state.uuid
    startTransition(() => {
      setActiveChannels(prev => {
        const next = new Map(prev)
        if (state.processing) {
          next.set(uuid, state)
        } else {
          next.delete(uuid)
        }
        return next
      })
    })
  })

  return activeChannels
}
