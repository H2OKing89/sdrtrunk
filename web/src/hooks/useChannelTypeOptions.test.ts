import { describe, expect, it } from 'vitest'
import type { ChannelTypeOptionsDTO } from '../api/client'
import canonicalOptionsFixture from './__fixtures__/channelTypeOptions.canonical.json'
import { DEFAULT_CHANNEL_TYPE_OPTIONS } from './useChannelTypeOptions'

describe('DEFAULT_CHANNEL_TYPE_OPTIONS', () => {
  it('stays in sync with the canonical backend ChannelTypeOptionsDTO fixture', () => {
    const canonicalOptions = canonicalOptionsFixture as ChannelTypeOptionsDTO
    expect(DEFAULT_CHANNEL_TYPE_OPTIONS).toEqual(canonicalOptions)
  })
})
