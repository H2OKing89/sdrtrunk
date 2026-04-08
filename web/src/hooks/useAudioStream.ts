import { useEffect, useRef, useCallback } from 'react'
import { useAuthStore } from '../store/authStore'
import { audioApi, authApi } from '../api/client'
import { useAudioStore } from '../store/audioStore'

const MIME_TYPE = 'audio/mpeg'
const MAX_BACKOFF_MS = 30_000
const BASE_BACKOFF_MS = 2_000
const MAX_RETRY_ATTEMPTS = 6
// Keep a small trailing window so SourceBuffer eviction reduces memory pressure
// without cutting too close to the current playback position.
const AUDIO_BUFFER_RETENTION_SEC = 10

/**
 * Manages an authenticated chunked MP3 stream fed into a MediaSource for an <audio> element.
 *
 * Features:
 * - Uses fetch() with the Bearer access token in the Authorization header when
 *   MediaSource is available.
 * - Falls back to a short-lived query token on the URL when MediaSource is not
 *   available, since browser <audio src> cannot send custom headers.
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
  const accessToken = useAuthStore(s => s.accessToken)
  const setStreamState = useAudioStore(s => s.setStreamState)
  const abortRef = useRef<AbortController | null>(null)
  const retryRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const backoffRef = useRef(BASE_BACKOFF_MS)
  const retryCountRef = useRef(0)
  const objectUrlRef = useRef<string | null>(null)
  /** Set to true after the first user interaction so autoplay is allowed. */
  const gestureRef = useRef(false)

  const cleanupObjectUrl = useCallback(() => {
    if (objectUrlRef.current) {
      URL.revokeObjectURL(objectUrlRef.current)
      objectUrlRef.current = null
    }
  }, [])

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

  const stopStream = useCallback((options?: { skipIdle?: boolean }) => {
    abortRef.current?.abort()
    abortRef.current = null
    if (retryRef.current !== null) {
      clearTimeout(retryRef.current)
      retryRef.current = null
    }
    retryCountRef.current = 0
    if (!options?.skipIdle) {
      setStreamState('idle')
    }
    cleanupObjectUrl()
    const el = audioRef.current
    if (el) {
      el.pause()
      el.src = ''
      el.load()
    }
  }, [audioRef, cleanupObjectUrl, setStreamState])

  const startStream = useCallback(async (uuid: string | null) => {
    stopStream({ skipIdle: true })
    backoffRef.current = BASE_BACKOFF_MS
    retryCountRef.current = 0
    setStreamState('connecting')

    const doConnect = async () => {
      const el = audioRef.current
      if (!el || !playing) return

      cleanupObjectUrl()

      // Check MediaSource support; fall back to direct src if unsupported.
      const useMediaSource = typeof MediaSource !== 'undefined' &&
        MediaSource.isTypeSupported(MIME_TYPE)

      if (!useMediaSource) {
        // <audio src> cannot send custom headers. Request a dedicated short-lived query token
        // instead of placing the full access token on the URL.
        let src = audioApi.streamUrl(uuid)
        if (accessToken) {
          try {
            const { accessToken: queryToken } = await authApi.queryToken(accessToken)
            const abs = new URL(src, window.location.href)
            abs.searchParams.set('token', queryToken)
            src = abs.toString()
          } catch (e) {
            console.warn('useAudioStream: failed to obtain query token for fallback stream URL', e)
            setStreamState('error', 'Authentication failed')
            return
          }
        }
        el.src = src
        el.load()
        setStreamState('connected')
        if (gestureRef.current) {
          el.play().catch((error: unknown) => {
            const errorName =
              error instanceof DOMException
                ? error.name
                : (typeof error === 'object' && error !== null && 'name' in error
                    ? String((error as { name?: unknown }).name)
                    : '')
            const errorMessage = error instanceof Error ? error.message : String(error ?? '')
            const isAutoplayRejection =
              errorName === 'NotAllowedError' || /autoplay|user gesture|play\(\) failed/i.test(errorMessage)

            if (!isAutoplayRejection) {
              console.warn('useAudioStream: play() failed after stream activation', error)
            }
          })
        }
        return
      }

      const ms = new MediaSource()
      const objectUrl = URL.createObjectURL(ms)
      objectUrlRef.current = objectUrl

      const abort = new AbortController()
      abortRef.current = abort

      const endStream = (reason?: EndOfStreamError) => {
        if (ms.readyState !== 'open') return
        if (reason) {
          console.warn('useAudioStream: ending stream with error reason:', reason)
        }
        try {
          if (reason) {
            ms.endOfStream(reason)
          } else {
            ms.endOfStream()
          }
        } catch {
          // Ignore ready-state races during teardown/reconnect.
        }
      }

      ms.addEventListener('sourceopen', async () => {
        let sb: SourceBuffer
        const scheduleRetry = (reason: string) => {
          if (abort.signal.aborted) return

          if (retryCountRef.current >= MAX_RETRY_ATTEMPTS) {
            setStreamState('error', reason)
            return
          }

          retryCountRef.current += 1
          const delay = backoffRef.current
          backoffRef.current = Math.min(backoffRef.current * 2, MAX_BACKOFF_MS)
          setStreamState('reconnecting', `Reconnecting audio (${retryCountRef.current}/${MAX_RETRY_ATTEMPTS})`)
          console.info(`useAudioStream: reconnecting in ${delay}ms`)
          retryRef.current = setTimeout(() => {
            retryRef.current = null
            if (!abort.signal.aborted) {
              void doConnect()
            }
          }, delay)
        }

        const waitForUpdateEndOrAbort = () => new Promise<boolean>(resolve => {
          const cleanup = () => {
            sb.removeEventListener('updateend', onUpdateEnd)
            abort.signal.removeEventListener('abort', onAbort)
          }

          const onUpdateEnd = () => {
            cleanup()
            resolve(true)
          }

          const onAbort = () => {
            cleanup()
            resolve(false)
          }

          sb.addEventListener('updateend', onUpdateEnd, { once: true })
          abort.signal.addEventListener('abort', onAbort, { once: true })
        })

        const waitForIdle = async () => {
          if (!sb.updating) return !abort.signal.aborted
          return waitForUpdateEndOrAbort()
        }

        try {
          sb = ms.addSourceBuffer(MIME_TYPE)
          sb.mode = 'sequence'
        } catch (e) {
          console.warn('useAudioStream: failed to add SourceBuffer', e)
          setStreamState('error', 'Browser audio playback initialization failed.')
          endStream('decode')
          return
        }

        const url = audioApi.streamUrl(uuid)
        const headers: Record<string, string> = {}
        if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`

        let response: Response
        try {
          response = await fetch(url, { headers, signal: abort.signal })
        } catch (e) {
          if (abort.signal.aborted) return
          console.warn('useAudioStream: fetch failed, scheduling retry', e)
          scheduleRetry('Could not connect to the audio stream.')
          return
        }

        if (!response.ok || !response.body) {
          console.warn('useAudioStream: stream response not ok:', response.status)
          scheduleRetry(`Audio stream request failed with HTTP ${response.status}.`)
          return
        }

        // Reset backoff on successful connection.
        backoffRef.current = BASE_BACKOFF_MS
        retryCountRef.current = 0
        setStreamState('connected')

        if (gestureRef.current) el.play().catch(() => {})

        const reader = response.body.getReader()
        abort.signal.addEventListener('abort', () => {
          reader.cancel().catch(() => {})
        }, { once: true })

        const pump = async () => {
          try {
            const { done, value } = await reader.read()
            if (done || abort.signal.aborted) {
              endStream()
              if (!abort.signal.aborted) scheduleRetry('Audio stream ended unexpectedly.')
              return
            }

            // Wait for SourceBuffer to be ready before appending.
            if (!(await waitForIdle())) {
              return
            }

            try {
              sb.appendBuffer(value)
              if (!(await waitForUpdateEndOrAbort())) {
                return
              }
            } catch (e) {
              if (abort.signal.aborted) {
                return
              }

              const errorName =
                e instanceof DOMException
                  ? e.name
                  : (typeof e === 'object' && e !== null && 'name' in e
                      ? String((e as { name?: unknown }).name)
                      : '')

              if (errorName === 'AbortError') {
                return
              }

              if (errorName !== 'QuotaExceededError') {
                console.warn('useAudioStream: appendBuffer failed with non-quota error', e)
                setStreamState('error', 'Audio buffering failed. Retrying stream connection.')
                endStream('decode')
                scheduleRetry('Audio buffering failed.')
                return
              }

              // QuotaExceededError: evict old data then retry append.
              try {
                const buffered = sb.buffered
                if (buffered.length > 0) {
                  const evictEnd = Math.max(0, buffered.end(buffered.length - 1) - AUDIO_BUFFER_RETENTION_SEC)
                  if (evictEnd > buffered.start(0)) {
                    sb.remove(buffered.start(0), evictEnd)
                    if (!(await waitForUpdateEndOrAbort())) {
                      return
                    }
                  }
                }
                if (abort.signal.aborted) {
                  return
                }
                sb.appendBuffer(value)
                if (!(await waitForUpdateEndOrAbort())) {
                  return
                }
              } catch (appendErr) {
                if (abort.signal.aborted) {
                  return
                }
                const appendErrorName =
                  appendErr instanceof DOMException
                    ? appendErr.name
                    : (typeof appendErr === 'object' && appendErr !== null && 'name' in appendErr
                        ? String((appendErr as { name?: unknown }).name)
                        : '')
                if (appendErrorName === 'AbortError') {
                  return
                }
                console.warn('useAudioStream: failed to append chunk after eviction', appendErr)
                setStreamState('error', 'Audio buffering failed after eviction. Retrying stream connection.')
                endStream('decode')
                scheduleRetry('Audio buffering failed after eviction.')
              }
            }

            if (!abort.signal.aborted) {
              void pump()
            }
          } catch (e) {
            if (abort.signal.aborted) return
            console.warn('useAudioStream: read error, reconnecting', e)
            endStream()
            scheduleRetry('Audio stream read failed.')
          }
        }

        void pump()
      }, { once: true })

      el.src = objectUrl
      el.load()
    }

    await doConnect()
  }, [cleanupObjectUrl, accessToken, audioRef, playing, setStreamState, stopStream])

  useEffect(() => {
    if (playing && channelUuid !== undefined) {
      startStream(channelUuid ?? null)
    }
    return () => stopStream()
  }, [playing, channelUuid, startStream, stopStream])
}
