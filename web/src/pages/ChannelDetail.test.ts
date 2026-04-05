import { describe, expect, it } from 'vitest'
import type { DecodeEventDTO } from '../api/client'
import { eventKey } from './ChannelDetail'

function legacyDelimitedKey(event: DecodeEventDTO) {
  return [
    event.channelUuid,
    event.timeStart,
    event.timeEnd,
    event.duration,
    event.eventType,
    event.protocol,
    event.from,
    event.to,
    event.details,
    event.frequencyHz,
    event.timeslot,
  ].join('|')
}

describe('ChannelDetail.eventKey', () => {
  it('avoids delimiter collisions when fields contain pipe characters', () => {
    const base: DecodeEventDTO = {
      channelUuid: 'channel-1',
      channelName: 'Dispatch',
      frequencyHz: 851_012_500,
      timeStart: 1000,
      timeEnd: 1100,
      duration: 100,
      eventType: 'CALL_GROUP',
      protocol: 'APCO25',
      from: 'alpha',
      to: 'gamma',
      details: 'details|segment',
      timeslot: 1,
    }

    const eventA: DecodeEventDTO = {
      ...base,
      from: 'alpha|beta',
      to: 'gamma',
    }

    const eventB: DecodeEventDTO = {
      ...base,
      from: 'alpha',
      to: 'beta|gamma',
    }

    expect(legacyDelimitedKey(eventA)).toBe(legacyDelimitedKey(eventB))
    expect(eventKey(eventA)).not.toBe(eventKey(eventB))
  })
})
