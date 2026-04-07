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
 *
 * @param seed - Optional initial snapshot. **Must be a stable reference**
 *   (e.g. memoized or a module-level constant). Passing an inline array literal
 *   or non-memoized value will cause the effect to fire on every render, but
 *   the de-dup guard (`seededRef`) ensures the map is only seeded once.
 */
export function useChannelState(
  seed: ChannelStateDTO[] = [],
): Map<string, ChannelStateDTO> {
  const [activeChannels, setActiveChannels] = useState<Map<string, ChannelStateDTO>>(new Map())
  const activeChannelsRef = useRef<Map<string, ChannelStateDTO>>(new Map())
  const flushQueuedRef = useRef(false)
  // Prevents re-seeding on every render when callers pass an unmemoized seed array.
  const seededRef = useRef(false)

  function scheduleFlush() {
    if (flushQueuedRef.current) {
      return
    }

    flushQueuedRef.current = true
    queueMicrotask(() => {
      flushQueuedRef.current = false
      const snapshot = new Map(activeChannelsRef.current)
      startTransition(() => {
        setActiveChannels(snapshot)
      })
    })
  }

  useEffect(() => {
    if (seed.length === 0 || seededRef.current) return
    seededRef.current = true

    if (activeChannelsRef.current.size > 0) {
      return
    }

    const seeded = new Map<string, ChannelStateDTO>()
    for (const ch of seed) {
      if (ch.uuid) seeded.set(ch.uuid, ch)
    }

    activeChannelsRef.current = seeded
    setActiveChannels(new Map(seeded))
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

    if (state.processing) {
      activeChannelsRef.current.set(uuid, state)
    } else {
      activeChannelsRef.current.delete(uuid)
    }

    scheduleFlush()
  })

  return activeChannels
}
