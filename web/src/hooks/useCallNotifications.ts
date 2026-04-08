import { useCallback, useRef } from 'react'
import type { ChannelStateDTO } from '../api/client'
import { useStompSubscription } from './useStompSubscription'

/**
 * Subscribes to `/topic/channels/state` and fires the browser Notification API
 * when a channel transitions from idle to processing (a new call begins).
 *
 * Only fires when:
 *   1. `enabled` is true (user opt-in, stored in notificationsStore).
 *   2. The browser has already granted `Notification.permission === 'granted'`.
 *
 * Notifications are deduplicated per channel UUID so that a single active
 * channel does not produce repeated alerts while it remains in processing state.
 */
export function useCallNotifications(enabled: boolean) {
  // Tracks which channel UUIDs are currently in processing state so we only
  // notify on a rising edge (idle → processing), not on every message.
  const processingRef = useRef<Set<string>>(new Set())

  const notifyForActiveChannel = useCallback((state: ChannelStateDTO, wasProcessing: boolean) => {
    if (
      wasProcessing ||
      !enabled ||
      typeof Notification === 'undefined' ||
      Notification.permission !== 'granted'
    ) {
      return
    }

    new Notification('sdrtrunk — Channel Active', {
      body: state.name || undefined,
      tag: `sdrtrunk-channel-${state.uuid}`,
      silent: true,
    })
  }, [enabled])

  useStompSubscription('/topic/channels/state', msg => {
    let state: ChannelStateDTO
    try {
      state = JSON.parse(msg.body) as ChannelStateDTO
    } catch (parseError) {
      console.warn('useCallNotifications: malformed STOMP payload on /topic/channels/state', {
        body: msg.body,
        error: parseError,
      })
      return
    }

    if (!state.uuid) return

    const wasProcessing = processingRef.current.has(state.uuid)

    if (state.processing) {
      processingRef.current.add(state.uuid)
      notifyForActiveChannel(state, wasProcessing)
    } else {
      processingRef.current.delete(state.uuid)
    }
  })
}
