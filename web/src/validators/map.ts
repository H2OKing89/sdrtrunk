import type { MapEntityDTO, MapTrackPointDTO } from '../api/client'

function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value)
}

function isNullableFiniteNumber(value: unknown): value is number | null {
  return value === null || isFiniteNumber(value)
}

function isNullableString(value: unknown): value is string | null {
  return value === null || typeof value === 'string'
}

function isMapTrackPoint(value: unknown): value is MapTrackPointDTO {
  if (!value || typeof value !== 'object') {
    return false
  }

  const point = value as Record<string, unknown>
  const timestampMs = point.timestampMs

  return isFiniteNumber(point.latitude)
    && isFiniteNumber(point.longitude)
    && isFiniteNumber(timestampMs)
    && timestampMs >= 0
    && (point.latitude as number) >= -90
    && (point.latitude as number) <= 90
    && (point.longitude as number) >= -180
    && (point.longitude as number) <= 180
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
    && (entity.latitude === null || ((entity.latitude as number) >= -90 && (entity.latitude as number) <= 90))
    && isNullableFiniteNumber(entity.longitude)
    && (entity.longitude === null || ((entity.longitude as number) >= -180 && (entity.longitude as number) <= 180))
    && isFiniteNumber(entity.lastSeen)
    && isNullableString(entity.protocol)
    && isNullableString(entity.aliasColor)
    && isNullableString(entity.aliasIcon)
    && Array.isArray(entity.trackHistory)
    && entity.trackHistory.every(isMapTrackPoint)
}
