import type { DecodeEventDTO } from '../api/client'

export type StableEvent = DecodeEventDTO & { _stableId: string }

const stampedEventIds = new WeakMap<DecodeEventDTO, string>()

/**
 * Generates a UUID, falling back to a plain-Math.random RFC4122 v4 generator
 * when crypto.randomUUID() is unavailable (non-secure / HTTP contexts).
 */
function generateUUID(): string {
  if (globalThis.isSecureContext && typeof globalThis.crypto?.randomUUID === 'function') {
    return globalThis.crypto.randomUUID()
  }
  // RFC4122 v4 fallback for non-secure contexts.
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0
    const v = c === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

function getStableEventId(event: DecodeEventDTO) {
  const existingId = stampedEventIds.get(event)
  if (existingId) {
    return existingId
  }

  const stableId = generateUUID()
  stampedEventIds.set(event, stableId)
  return stableId
}

export function stampEvents(batch: DecodeEventDTO[]): StableEvent[] {
  return batch.map(event => ({ ...event, _stableId: getStableEventId(event) }))
}

