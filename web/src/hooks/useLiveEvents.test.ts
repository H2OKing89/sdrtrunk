import { describe, expect, it } from 'vitest'
import { isDecodeEventDTO } from './useLiveEvents'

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
  it('rejects malformed payloads', () => {
    expect(isDecodeEventDTO({ channelName: 'x' })).toBe(false)
  })
})
