import { useEffect, useRef } from 'react'
import type { IMessage } from '@stomp/stompjs'
import { useStompStore } from '../store/stompStore'

/**
 * Subscribe to a STOMP topic while the component is mounted.
 * Re-subscribes automatically after reconnects.
 *
 * @param topic   STOMP topic, e.g. "/topic/events"
 * @param handler Called for each incoming message frame
 * @param enabled Set to false to disable the subscription without unmounting
 */
export function useStompSubscription(
  topic: string,
  handler: (msg: IMessage) => void,
  enabled = true,
) {
  const client = useStompStore(s => s.client)
  const connected = useStompStore(s => s.connected)
  const handlerRef = useRef(handler)
  handlerRef.current = handler

  useEffect(() => {
    if (!enabled || !client || !connected) return
    let sub: { unsubscribe: () => void } | null = null
    try {
      sub = client.subscribe(topic, msg => handlerRef.current(msg))
    } catch (error) {
      console.warn(`useStompSubscription: failed to subscribe to ${topic}`, error)
      return
    }
    return () => {
      try {
        sub?.unsubscribe()
      } catch (error) {
        console.warn(`useStompSubscription: failed to unsubscribe from ${topic}`, error)
      }
    }
  }, [topic, enabled, client, connected])
}
