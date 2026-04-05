import { useEffect, useRef } from 'react'
import { useSpectrumStore, type SpectrumMeta } from '../store/spectrumStore'

const MAX_BACKOFF_MS = 16_000
const INITIAL_BACKOFF_MS = 500
const MAX_RECONNECT_ATTEMPTS = 8
const MAX_BIN_COUNT = 1_000_000

function withReconnectJitter(delay: number) {
  const jitterWindow = Math.max(100, Math.round(delay * 0.2))
  const jitter = Math.floor(Math.random() * (jitterWindow * 2 + 1)) - jitterWindow
  return Math.max(INITIAL_BACKOFF_MS, Math.min(MAX_BACKOFF_MS, delay + jitter))
}

/**
 * Manages the binary WebSocket connection to `/ws/spectrum`.
 *
 * Binary frame layout (big-endian):
 *   Bytes  0- 7  int64   center frequency Hz
 *   Bytes  8-11  float32 sample rate Hz
 *   Bytes 12-13  uint16  bin count
 *   Bytes 14+    float32 × binCount   dB values
 *
 * @param tunerId  The tuner to stream. Pass `null` to let the server pick the first available.
 */
export function useSpectrumStream(tunerId: string | null) {
  const setStatus = useSpectrumStore((s) => s.setStatus)
  const setMeta = useSpectrumStore((s) => s.setMeta)
  const setLatestFrame = useSpectrumStore((s) => s.setLatestFrame)
  const reset = useSpectrumStore((s) => s.reset)

  const wsRef = useRef<WebSocket | null>(null)
  const metaRef = useRef<SpectrumMeta | null>(null)
  const backoffRef = useRef(INITIAL_BACKOFF_MS)
  const retryCountRef = useRef(0)
  const reconnectTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const unmountedRef = useRef(false)

  useEffect(() => {
    unmountedRef.current = false
    backoffRef.current = INITIAL_BACKOFF_MS
    retryCountRef.current = 0

    function buildUrl(): string {
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const host = window.location.host
      let url = `${protocol}//${host}/ws/spectrum`
      if (tunerId) url += `?tunerId=${encodeURIComponent(tunerId)}`
      return url
    }

    function decodeFrame(buffer: ArrayBuffer): void {
      if (buffer.byteLength < 14) return

      const view = new DataView(buffer)
      // int64 center frequency — BigInt required; safely down-cast to Number for Hz range
      const centerFrequencyHz = Number(view.getBigInt64(0, false))
      const sampleRateHz = view.getFloat32(8, false)
      const binCount = view.getUint16(12, false)

      if (binCount < 1 || binCount > MAX_BIN_COUNT) return

      const expectedByteLength = 14 + binCount * 4
      if (expectedByteLength > buffer.byteLength) return

      const bins = new Float32Array(binCount)
      for (let index = 0; index < binCount; index += 1) {
        bins[index] = view.getFloat32(14 + index * 4, false)
      }

      // Update meta when frequency/sampleRate may have changed (cheap comparison).
      // Dual-source pattern: the STOMP subscription may have already populated `meta` with
      // tuner identity fields (tunerId, tunerName, frameRate) that this binary stream does
      // not carry.  We merge the frame-derived fields on top of whatever is in the store so
      // neither source overwrites the other's exclusive fields.
      const currentMeta = useSpectrumStore.getState().meta
      if (currentMeta) {
        metaRef.current = currentMeta
      }
      if (
        currentMeta === null ||
        currentMeta.centerFrequencyHz !== centerFrequencyHz ||
        currentMeta.sampleRateHz !== sampleRateHz ||
        currentMeta.binCount !== binCount
      ) {
        const partial: Partial<SpectrumMeta> = { centerFrequencyHz, sampleRateHz, binCount }
        const base: SpectrumMeta =
          metaRef.current
          ?? currentMeta
          ?? { tunerId: '', tunerName: '', centerFrequencyHz: 0, sampleRateHz: 0, binCount: 0, frameRate: 0 }
        const nextMeta = { ...base, ...partial }
        metaRef.current = nextMeta
        setMeta(nextMeta)
      }

      setLatestFrame({ centerFrequencyHz, sampleRateHz, bins })
    }

    function connect() {
      if (unmountedRef.current) return

      setStatus('connecting')

      const ws = new WebSocket(buildUrl())
      ws.binaryType = 'arraybuffer'
      wsRef.current = ws

      ws.onopen = () => {
        if (unmountedRef.current) { ws.close(); return }
        backoffRef.current = INITIAL_BACKOFF_MS
        retryCountRef.current = 0
        setStatus('connected')
      }

      ws.onmessage = (evt: MessageEvent<ArrayBuffer>) => {
        if (!(evt.data instanceof ArrayBuffer)) {
          const payloadType = evt.data === null ? 'null' : typeof evt.data
          console.warn('useSpectrumStream ws.onmessage: expected ArrayBuffer for decodeFrame', {
            payloadType,
            payload: evt.data,
          })
          return
        }
        decodeFrame(evt.data)
      }

      ws.onerror = () => {
        // onclose always fires after onerror; handle reconnect there
        setStatus('error', 'WebSocket error')
      }

      ws.onclose = () => {
        if (unmountedRef.current) return
        setStatus('disconnected')

        if (retryCountRef.current >= MAX_RECONNECT_ATTEMPTS) {
          if (reconnectTimerRef.current !== null) {
            clearTimeout(reconnectTimerRef.current)
            reconnectTimerRef.current = null
          }
          setStatus('failed', 'Spectrum stream reconnect limit reached')
          return
        }

        const delay = backoffRef.current
        const reconnectDelay = withReconnectJitter(delay)
        backoffRef.current = Math.min(delay * 2, MAX_BACKOFF_MS)
        retryCountRef.current += 1

        if (reconnectTimerRef.current !== null) {
          clearTimeout(reconnectTimerRef.current)
        }

        reconnectTimerRef.current = setTimeout(() => {
          reconnectTimerRef.current = null
          connect()
        }, reconnectDelay)
      }
    }

    connect()

    return () => {
      unmountedRef.current = true
      if (reconnectTimerRef.current !== null) {
        clearTimeout(reconnectTimerRef.current)
        reconnectTimerRef.current = null
      }
      const ws = wsRef.current
      wsRef.current = null
      if (ws) ws.close()
      metaRef.current = null
      reset()
    }
  }, [tunerId]) // eslint-disable-line react-hooks/exhaustive-deps -- useSpectrumStream intentionally re-runs only for tunerId; Zustand selectors used inside are stable.
}
