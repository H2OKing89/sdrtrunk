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
})