import type { MapEntityDTO } from '../api/client'

function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value)
}

function isNullableFiniteNumber(value: unknown): value is number | null {
  return value === null || isFiniteNumber(value)
}

function isNullableString(value: unknown): value is string | null {
  return value === null || typeof value === 'string'
}

function isMapTrackPoint(value: unknown): boolean {
  if (!value || typeof value !== 'object') {
    return false
  }

  const point = value as Record<string, unknown>
  return isFiniteNumber(point.latitude)
    && isFiniteNumber(point.longitude)
    && isFiniteNumber(point.timestampMs)
}

export function isMapEntityPayload(value: unknown): value is MapEntityDTO {
  if (!value || typeof value !== 'object') {
    return false
  }

  const entity = value as Record<string, unknown>

  return typeof entity.id === 'string'
    && entity.id.length > 0
    && typeof entity.label === 'string'
    && isNullableFiniteNumber(entity.latitude)
    && isNullableFiniteNumber(entity.longitude)
    && isFiniteNumber(entity.lastSeen)
    && isNullableString(entity.protocol)
    && isNullableString(entity.aliasColor)
    && isNullableString(entity.aliasIcon)
    && Array.isArray(entity.trackHistory)
    && entity.trackHistory.every(isMapTrackPoint)
}
