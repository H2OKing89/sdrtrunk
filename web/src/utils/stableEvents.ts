import type { DecodeEventDTO } from '../api/client'

export type StableEvent = DecodeEventDTO & { _stableId: string }

export function stampEvents(batch: DecodeEventDTO[]): StableEvent[] {
  return batch.map(e => ({ ...e, _stableId: `${Date.now()}-${Math.random()}` }))
}
