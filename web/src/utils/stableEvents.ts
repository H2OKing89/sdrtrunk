import type { DecodeEventDTO } from '../api/client'

export type StableEvent = DecodeEventDTO & { _stableId: string }

const stampedEventIds = new WeakMap<DecodeEventDTO, string>()

function getStableEventId(event: DecodeEventDTO) {
  const existingId = stampedEventIds.get(event)
  if (existingId) {
    return existingId
  }

  const stableId = crypto.randomUUID()
  stampedEventIds.set(event, stableId)
  return stableId
}

export function stampEvents(batch: DecodeEventDTO[]): StableEvent[] {
  return batch.map(event => ({ ...event, _stableId: getStableEventId(event) }))
}

