import { useEffect, useRef, useCallback } from 'react'
import { useAuthStore } from '../store/authStore'
import { audioApi } from '../api/client'

const MIME_TYPE = 'audio/mpeg'
const MAX_BACKOFF_MS = 30_000
const BASE_BACKOFF_MS = 2_000

/**
 * Manages an authenticated chunked MP3 stream fed into a MediaSource for an <audio> element.
 *
 * Features:
 * - Uses fetch() with the Authorization header so Basic-auth credentials are sent correctly
 *   (browser <audio src> cannot send custom headers).
 * - Gates el.play() on a user-gesture flag to satisfy browser autoplay policy.
 * - Reconnects with exponential back-off when the fetch stream closes unexpectedly.
 *
 * @param audioRef  ref to the <audio> element to drive
 * @param channelUuid  channel UUID to stream, or null for all-channels; undefined = disabled
 * @param playing  whether streaming should be active
 */
export function useAudioStream(
  audioRef: React.RefObject<HTMLAudioElement | null>,
  channelUuid: string | null | undefined,
  playing: boolean,
) {
  const credentials = useAuthStore(s => s.credentials)
  const abortRef = useRef<AbortController | null>(null)
  const retryRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const backoffRef = useRef(BASE_BACKOFF_MS)
  /** Set to true after the first user interaction so autoplay is allowed. */
  const gestureRef = useRef(false)

  // Track user gesture for autoplay policy.
  useEffect(() => {
    const mark = () => { gestureRef.current = true }
    window.addEventListener('pointerdown', mark, { once: true })
    window.addEventListener('keydown', mark, { once: true })
    return () => {
      window.removeEventListener('pointerdown', mark)
      window.removeEventListener('keydown', mark)
    }
  }, [])

  const stopStream = useCallback(() => {
    abortRef.current?.abort()
    abortRef.current = null
    if (retryRef.current !== null) {
      clearTimeout(retryRef.current)
      retryRef.current = null
    }
    const el = audioRef.current
    if (el) {
      el.pause()
      el.src = ''
      el.load()
    }
  }, [audioRef])

  const startStream = useCallback(async (uuid: string | null) => {
    stopStream()
    backoffRef.current = BASE_BACKOFF_MS

    const doConnect = async () => {
      const el = audioRef.current
      if (!el || !playing) return

      // Check MediaSource support; fall back to direct src if unsupported.
      const useMediaSource = typeof MediaSource !== 'undefined' &&
        MediaSource.isTypeSupported(MIME_TYPE)

      if (!useMediaSource) {
        // Direct URL (only works when auth is disabled or when credentials are embedded).
        const url = audioApi.streamUrl(uuid)
        el.src = url
        el.load()
        if (gestureRef.current) el.play().catch(() => {})
        return
      }

      const ms = new MediaSource()
      const objectUrl = URL.createObjectURL(ms)

      const abort = new AbortController()
      abortRef.current = abort

      ms.addEventListener('sourceopen', async () => {
        URL.revokeObjectURL(objectUrl)
        let sb: SourceBuffer
        try {
          sb = ms.addSourceBuffer(MIME_TYPE)
          sb.mode = 'sequence'
        } catch (e) {
          console.warn('useAudioStream: failed to add SourceBuffer', e)
          ms.endOfStream('decode')
          return
        }

        const url = audioApi.streamUrl(uuid)
        const headers: Record<string, string> = {}
        if (credentials) headers['Authorization'] = `Basic ${credentials}`

        let response: Response
        try {
          response = await fetch(url, { headers, signal: abort.signal })
        } catch (e) {
          if (abort.signal.aborted) return
          console.warn('useAudioStream: fetch failed, scheduling retry', e)
          scheduleRetry(uuid)
          return
        }

        if (!response.ok || !response.body) {
          console.warn('useAudioStream: stream response not ok:', response.status)
          scheduleRetry(uuid)
          return
        }

        // Reset backoff on successful connection.
        backoffRef.current = BASE_BACKOFF_MS

        if (gestureRef.current) el.play().catch(() => {})

        const reader = response.body.getReader()
        const pump = async () => {
          try {
            const { done, value } = await reader.read()
            if (done || abort.signal.aborted) {
              try { ms.endOfStream() } catch { /* ignore if already ended */ }
              if (!abort.signal.aborted) scheduleRetry(uuid)
              return
            }

            // Wait for SourceBuffer to be ready before appending.
            if (sb.updating) {
              await new Promise<void>(resolve =>
                sb.addEventListener('updateend', () => resolve(), { once: true }))
            }

            try {
              sb.appendBuffer(value)
              await new Promise<void>(resolve =>
                sb.addEventListener('updateend', () => resolve(), { once: true }))
            } catch (e) {
              // QuotaExceededError or AbortError: evict old data then retry append.
              try {
                const buffered = sb.buffered
                if (buffered.length > 0) {
                  const evictEnd = Math.max(0, buffered.end(buffered.length - 1) - 10)
                  if (evictEnd > buffered.start(0)) {
                    sb.remove(buffered.start(0), evictEnd)
                    await new Promise<void>(resolve =>
                      sb.addEventListener('updateend', () => resolve(), { once: true }))
                  }
                }
                sb.appendBuffer(value)
                await new Promise<void>(resolve =>
                  sb.addEventListener('updateend', () => resolve(), { once: true }))
              } catch { /* give up on this chunk */ }
            }
            pump()
          } catch (e) {
            if (abort.signal.aborted) return
            console.warn('useAudioStream: read error, reconnecting', e)
            try { ms.endOfStream() } catch { /* ignore */ }
            scheduleRetry(uuid)
          }
        }
        pump()
      }, { once: true })

      el.src = objectUrl
      el.load()
    }

    const scheduleRetry = (_uuid: string | null) => {
      if (abortRef.current?.signal.aborted) return
      const delay = backoffRef.current
      backoffRef.current = Math.min(backoffRef.current * 2, MAX_BACKOFF_MS)
      console.info(`useAudioStream: reconnecting in ${delay}ms`)
      retryRef.current = setTimeout(() => doConnect(), delay)
    }

    await doConnect()
  }, [credentials, audioRef, playing, stopStream])

  useEffect(() => {
    if (playing && channelUuid !== undefined) {
      startStream(channelUuid ?? null)
    } else {
      stopStream()
    }
    return () => stopStream()
  }, [playing, channelUuid, startStream, stopStream])
}
