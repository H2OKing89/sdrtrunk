import { useEffect, useRef } from 'react'
import { useQuery } from '@tanstack/react-query'
import { channelsApi, type ChannelTypeOptionsDTO } from '../api/client'

// The backend ChannelTypeOptionsDTO response is the source of truth. Keep this fallback in sync with
// web/src/hooks/__fixtures__/channelTypeOptions.canonical.json; useChannelTypeOptions.test.ts enforces this.
export const DEFAULT_CHANNEL_TYPE_OPTIONS: ChannelTypeOptionsDTO = {
  decoderTypes: ['AM', 'DMR', 'LTR', 'LTR_NET', 'MPT1327', 'NBFM', 'PASSPORT', 'P25_PHASE1', 'P25_PHASE2'],
  auxiliaryDecoders: ['DCS', 'FLEETSYNC2', 'LJ_1200', 'MDC1200', 'TAIT_1200'],
  recordingTypes: [
    'AUDIO',
    'BASEBAND',
    'DEMODULATED_BIT_STREAM',
    'TRAFFIC_BASEBAND',
    'TRAFFIC_DEMODULATED_BIT_STREAM',
    'MBE_CALL_SEQUENCE',
    'TRAFFIC_MBE_CALL_SEQUENCE',
  ],
  eventLogTypes: [
    'DECODED_MESSAGE',
    'TRAFFIC_DECODED_MESSAGE',
    'CALL_EVENT',
    'TRAFFIC_CALL_EVENT',
  ],
}

export function useChannelTypeOptions() {
  const lastLoggedErrorRef = useRef<unknown>(null)

  const query = useQuery({
    queryKey: ['channels', 'type-options'],
    queryFn: channelsApi.getTypeOptions,
    staleTime: 5 * 60_000,
    gcTime: 30 * 60_000,
  })

  useEffect(() => {
    if (query.error && query.error !== lastLoggedErrorRef.current) {
      console.warn('useChannelTypeOptions: failed to load channel type options, using built-in defaults', query.error)
      lastLoggedErrorRef.current = query.error
    } else if (!query.error) {
      lastLoggedErrorRef.current = null
    }
  }, [query.error])

  return {
    ...query,
    options: query.data ?? DEFAULT_CHANNEL_TYPE_OPTIONS,
  }
}