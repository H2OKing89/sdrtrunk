import { describe, expect, it } from 'vitest'
import type { DecodeEventDTO } from '../api/client'
import { stampEvents } from './stableEvents'

describe('stampEvents', () => {
  it('reuses stable ids when called multiple times with the same batch objects', () => {
    const batch: DecodeEventDTO[] = [
      {
        channelUuid: 'channel-1',
        channelName: 'Fire Dispatch',
        frequencyHz: 851012500,
        timeStart: 1_234_567_890,
        timeEnd: 1_234_567_980,
        duration: 90,
        eventType: 'CALL_GROUP',
        protocol: 'APCO25',
        from: '1201',
        to: 'Dispatch',
        details: 'Unit voice grant',
        timeslot: 1,
      },
      {
        channelUuid: 'channel-2',
        channelName: 'EMS',
        frequencyHz: 851112500,
        timeStart: 1_234_568_000,
        timeEnd: 1_234_568_050,
        duration: 50,
        eventType: 'DATA_PACKET',
        protocol: 'DMR',
        from: '221',
        to: 'Hospital',
        details: 'Telemetry',
        timeslot: 2,
      },
    ]

    const firstStamped = stampEvents(batch)
    const secondStamped = stampEvents(batch)

    expect(firstStamped.map(event => event._stableId)).toEqual(
      secondStamped.map(event => event._stableId),
    )
  })

  it('produces distinct _stableId values for two different event objects', () => {
    const eventA: DecodeEventDTO = {
      channelUuid: 'channel-1',
      channelName: 'Fire',
      frequencyHz: 851012500,
      timeStart: 1_000,
      timeEnd: 1_100,
      duration: 100,
      eventType: 'CALL_GROUP',
      protocol: 'APCO25',
      from: '1',
      to: '2',
      details: 'a',
      timeslot: 1,
    }
    const eventB: DecodeEventDTO = {
      channelUuid: 'channel-2',
      channelName: 'EMS',
      frequencyHz: 852000000,
      timeStart: 2_000,
      timeEnd: 2_100,
      duration: 100,
      eventType: 'DATA_PACKET',
      protocol: 'DMR',
      from: '3',
      to: '4',
      details: 'b',
      timeslot: 2,
    }

    const [stampedA] = stampEvents([eventA])
    const [stampedB] = stampEvents([eventB])

    expect(stampedA._stableId).not.toEqual(stampedB._stableId)
  })

  it('produces distinct _stableId values for different object instances with identical field values', () => {
    const fields: DecodeEventDTO = {
      channelUuid: 'channel-x',
      channelName: 'Identical',
      frequencyHz: 851012500,
      timeStart: 1_000,
      timeEnd: 1_100,
      duration: 100,
      eventType: 'CALL_GROUP',
      protocol: 'APCO25',
      from: '10',
      to: '20',
      details: 'same',
      timeslot: 1,
    }
    // Two distinct object references with the same field values.
    const instanceA: DecodeEventDTO = { ...fields }
    const instanceB: DecodeEventDTO = { ...fields }

    const [stampedA] = stampEvents([instanceA])
    const [stampedB] = stampEvents([instanceB])

    // Each object instance gets its own UUID because stampedEventIds is keyed by reference.
    expect(stampedA._stableId).not.toEqual(stampedB._stableId)
  })

  it('returns an empty array without throwing when given an empty batch', () => {
    expect(() => stampEvents([])).not.toThrow()
    expect(stampEvents([])).toEqual([])
  })
})