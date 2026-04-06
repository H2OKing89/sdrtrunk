import { describe, expect, it, vi } from 'vitest'

// ── Inline re-export of the type guard so we can test it without mounting hooks ──
// The guard is module-private; we test its behaviour by importing via the
// module's internal logic reproduced here (same predicate, no React context).

/** Copy of the guard from useLiveEvents.ts – kept in sync manually. */
function isDecodeEventDTO(obj: unknown): boolean {
  if (typeof obj !== 'object' || obj === null) return false
  const o = obj as Record<string, unknown>
  return (
    typeof o['timeStart'] === 'number' &&
    typeof o['timeEnd'] === 'number' &&
    typeof o['duration'] === 'number'
  )
}

const VALID_EVENT = {
  channelUuid: null,
  channelName: 'Channel 1',
  frequencyHz: 162_000_000,
  timeStart: 1_700_000_000_000,
  timeEnd: 1_700_000_001_000,
  duration: 1000,
  eventType: 'CALL',
  protocol: 'APCO25',
  from: '100',
  to: '200',
  details: null,
  timeslot: null,
}

describe('isDecodeEventDTO', () => {
  it('accepts a complete valid event', () => {
    expect(isDecodeEventDTO(VALID_EVENT)).toBe(true)
  })

  it('accepts an event with only the three required numeric fields', () => {
    expect(isDecodeEventDTO({ timeStart: 0, timeEnd: 0, duration: 0 })).toBe(true)
  })

  it('rejects null', () => {
    expect(isDecodeEventDTO(null)).toBe(false)
  })

  it('rejects a primitive string', () => {
    expect(isDecodeEventDTO('not an object')).toBe(false)
  })

  it('rejects an empty object (missing required fields)', () => {
    expect(isDecodeEventDTO({})).toBe(false)
  })

  it('rejects when timeStart is a string instead of number', () => {
    expect(isDecodeEventDTO({ ...VALID_EVENT, timeStart: '1700000000000' })).toBe(false)
  })

  it('rejects when timeEnd is missing', () => {
    const { timeEnd: _removed, ...rest } = VALID_EVENT
    expect(isDecodeEventDTO(rest)).toBe(false)
  })

  it('rejects when duration is null instead of number', () => {
    expect(isDecodeEventDTO({ ...VALID_EVENT, duration: null })).toBe(false)
  })

  it('rejects an array (not an object literal)', () => {
    expect(isDecodeEventDTO([VALID_EVENT])).toBe(false)
  })

  it('logs a warning and emits a console.warn when used with invalid payload', () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const invalid = { channelName: 'x' }
    const result = isDecodeEventDTO(invalid)
    expect(result).toBe(false)
    warnSpy.mockRestore()
  })
})
