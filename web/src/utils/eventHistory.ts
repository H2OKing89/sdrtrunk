import type { DecodeEventDTO } from '../api/client'

export type EventScope = 'all' | 'calls' | 'data' | 'other'

export function eventBucket(eventType: string | null): Exclude<EventScope, 'all'> {
  if (!eventType) return 'other'
  if (eventType.startsWith('CALL')) return 'calls'
  if (eventType.startsWith('DATA') || eventType.includes('GPS') || eventType.includes('PACKET')) return 'data'
  return 'other'
}

export function mergeDecodeEventBatch(
  existing: DecodeEventDTO[] | undefined,
  incoming: DecodeEventDTO[],
  maxEvents: number,
): DecodeEventDTO[] {
  const retained = existing ? [...existing] : []
  if (incoming.length === 0) {
    return retained
  }

  const next = [...incoming, ...retained]
  return next.length > maxEvents ? next.slice(0, maxEvents) : next
}

export function matchesEventTextFilter(
  event: DecodeEventDTO,
  filter: string,
  scope: EventScope,
  protocol: string,
  eventType: string,
  sinceMs: number | null,
): boolean {
  const matchesScope = scope === 'all' || eventBucket(event.eventType) === scope
  const matchesProtocol = protocol === 'all' || event.protocol === protocol
  const matchesType = eventType === 'all' || event.eventType === eventType
  const matchesSince = sinceMs == null || event.timeStart >= sinceMs

  if (!matchesScope || !matchesProtocol || !matchesType || !matchesSince) {
    return false
  }

  if (!filter) {
    return true
  }

  const normalizedFilter = filter.trim().toLowerCase()
  if (!normalizedFilter) {
    return true
  }

  return [
    event.channelName,
    event.channelUuid,
    event.eventType,
    event.protocol,
    event.from,
    event.to,
    event.details,
    event.frequencyHz,
  ].some(value => String(value ?? '').toLowerCase().includes(normalizedFilter))
}