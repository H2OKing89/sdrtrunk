import { describe, expect, it } from 'vitest'
import type { ChannelDTO, TunerDTO } from '../api/client'
import {
  buildChannelRequestFromDraft,
  compareChannelDraftToChannel,
  createChannelDraft,
  createEmptyChannelDraft,
  deriveTunerNames,
} from './channelDraft'

function createChannel(overrides: Partial<ChannelDTO> = {}): ChannelDTO {
  return {
    id: 7,
    uuid: 'channel-uuid',
    name: 'Metro Dispatch',
    system: 'Metro',
    site: 'North',
    aliasListName: 'Dispatch',
    decoderType: 'P25_PHASE1',
    frequencyList: [851012500, 851262500],
    enabled: true,
    processing: false,
    autoStart: true,
    decoderConfig: { modulation: 'C4FM' },
    auxiliaryDecoders: ['FLEETSYNC2'],
    recordingTypes: ['BASEBAND', 'MBE_CALL_SEQUENCE'],
    eventLogTypes: ['CALL_EVENT'],
    autoStartOrder: 4,
    preferredTuner: 'Tuner A',
    preferredFrequencyHz: 851262500,
    frequencyRotationDelayMs: 2000,
    ...overrides,
  }
}

describe('channelDraft', () => {
  it('creates an empty draft for the create flow', () => {
    expect(createEmptyChannelDraft()).toEqual({
      name: '',
      system: '',
      site: '',
      aliasListName: '',
      frequencyListText: '',
      decoderType: '',
      decoderConfig: {},
      auxiliaryDecoders: [],
      recordingTypes: [],
      eventLogTypes: [],
      autoStart: false,
      preferredTuner: '',
      preferredFrequencyHz: '',
      frequencyRotationDelayMs: '',
      autoStartOrder: '',
    })
  })

  it('builds a trimmed request payload from a draft', () => {
    const result = buildChannelRequestFromDraft({
      ...createEmptyChannelDraft(),
      name: '  Metro Dispatch  ',
      system: '  Metro  ',
      site: ' North ',
      aliasListName: ' Dispatch ',
      decoderType: ' P25_PHASE1 ',
      frequencyListText: '851012500\n851262500',
      preferredTuner: ' Tuner A ',
      preferredFrequencyHz: '851262500',
      frequencyRotationDelayMs: '2000',
      autoStart: true,
      autoStartOrder: '3',
    })

    expect(result).toEqual({
      request: {
        name: 'Metro Dispatch',
        system: 'Metro',
        site: 'North',
        aliasListName: 'Dispatch',
        frequencyHz: 851012500,
        frequencyList: [851012500, 851262500],
        decoderType: 'P25_PHASE1',
        decoderConfig: {},
        auxiliaryDecoders: [],
        recordingTypes: [],
        eventLogTypes: [],
        autoStart: true,
        preferredTuner: 'Tuner A',
        preferredFrequencyHz: 851262500,
        frequencyRotationDelayMs: 2000,
        autoStartOrder: 3,
      },
    })
  })

  it('rejects invalid frequency input', () => {
    const result = buildChannelRequestFromDraft({
      ...createEmptyChannelDraft(),
      name: 'Metro Dispatch',
      decoderType: 'P25_PHASE1',
      frequencyListText: '851012500,not-a-number',
    })

    expect(result).toEqual({
      error: 'Frequency "not-a-number" must be a positive integer in Hz.',
    })
  })

  it('treats reordered toggle lists as unchanged while preserving frequency order', () => {
    const channel = createChannel()
    const draft = createChannelDraft(channel)

    draft.frequencyListText = '851012500, 851262500'
    draft.recordingTypes = ['MBE_CALL_SEQUENCE', 'BASEBAND']

    expect(compareChannelDraftToChannel(draft, channel)).toBe(true)

    draft.frequencyListText = '851262500,851012500'

    expect(compareChannelDraftToChannel(draft, channel)).toBe(false)
  })

  it('derives sorted unique tuner names for datalist inputs', () => {
    const tuners: TunerDTO[] = [
      { id: '2', type: 'RTL', name: 'Zulu', centerFrequencyHz: null, sampleRate: null, enabled: true, status: 'ENABLED' },
      { id: '1', type: 'RTL', name: 'Alpha', centerFrequencyHz: null, sampleRate: null, enabled: true, status: 'ENABLED' },
      { id: '3', type: 'RTL', name: 'Alpha', centerFrequencyHz: null, sampleRate: null, enabled: false, status: 'DISABLED' },
    ]

    expect(deriveTunerNames(tuners)).toEqual(['Alpha', 'Zulu'])
  })
})