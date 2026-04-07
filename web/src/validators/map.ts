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

/** Returns true when lat is a finite number within the valid geographic range [-90, 90]. */
function isLatitudeInRange(lat: number): boolean {
  return Number.isFinite(lat) && lat >= -90 && lat <= 90
}

/** Returns true when lon is a finite number within the valid geographic range [-180, 180]. */
function isLongitudeInRange(lon: number): boolean {
  return Number.isFinite(lon) && lon >= -180 && lon <= 180
}

function isMapTrackPoint(value: unknown): value is MapTrackPointDTO {
  if (!value || typeof value !== 'object') {
    return false
  }

  const point = value as Record<string, unknown>
  const timestampMs = point.timestampMs

  return isFiniteNumber(point.latitude)
    && isLatitudeInRange(point.latitude as number)
    && isFiniteNumber(point.longitude)
    && isLongitudeInRange(point.longitude as number)
    && isFiniteNumber(timestampMs)
    && timestampMs >= 0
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
    && (entity.latitude === null || isLatitudeInRange(entity.latitude as number))
    && isNullableFiniteNumber(entity.longitude)
    && (entity.longitude === null || isLongitudeInRange(entity.longitude as number))
    && isFiniteNumber(entity.lastSeen)
    && isNullableString(entity.protocol)
    && isNullableString(entity.aliasColor)
    && isNullableString(entity.aliasIcon)
    && Array.isArray(entity.trackHistory)
    && entity.trackHistory.every(isMapTrackPoint)
}
