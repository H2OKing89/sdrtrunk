import { useRef, useEffect, type SyntheticEvent } from 'react'
import { useShallow } from 'zustand/react/shallow'
import { useAudioStore } from '../../store/audioStore'
import { useAudioStream } from '../../hooks/useAudioStream'

function deriveChannelLabel(channelUuid: string | null | undefined): string | null {
  if (channelUuid === null) {
    return 'All Channels'
  }

  if (channelUuid) {
    return `Channel ${channelUuid.slice(0, 8)}…`
  }

  return null
}

/**
 * Persistent audio player bottom bar rendered once in AppShell (outside the route outlet).
 *
 * Wires together:
 * - audioStore (play/stop/volume/mute state)
 * - useAudioStream (authenticated fetch → MediaSource → hidden \<audio\> element)
 */
export function AudioPlayer() {
  const {
    channelUuid,
    playing,
    volume,
    muted,
    streamStatus,
    streamError,
    play,
    stop,
    setVolume,
    setMuted,
    setStreamState,
  } = useAudioStore(useShallow(s => ({
    channelUuid: s.channelUuid,
    playing: s.playing,
    volume: s.volume,
    muted: s.muted,
    streamStatus: s.streamStatus,
    streamError: s.streamError,
    play: s.play,
    stop: s.stop,
    setVolume: s.setVolume,
    setMuted: s.setMuted,
    setStreamState: s.setStreamState,
  })))

  const audioRef = useRef<HTMLAudioElement>(null)

  // Wire the stream lifecycle to the audio element.
  useAudioStream(audioRef, channelUuid, playing)

  // Keep HTML element volume/mute in sync with store.
  useEffect(() => {
    const el = audioRef.current
    if (!el) return
    el.volume = volume
    el.muted = muted
  }, [volume, muted])

  const channelLabel = deriveChannelLabel(channelUuid)

  const statusLabel = streamStatus === 'connecting'
    ? 'Connecting audio…'
    : streamStatus === 'reconnecting'
    ? 'Reconnecting audio…'
    : streamStatus === 'error'
    ? (streamError ?? 'Audio stream unavailable')
    : null

  const reportAudioError = (event: SyntheticEvent<HTMLAudioElement, Event>) => {
    const targetError = event.currentTarget.error
    const elementError = audioRef.current?.error
    const mediaError = targetError ?? elementError
    const currentSrc = audioRef.current?.currentSrc ?? event.currentTarget.currentSrc

    if (!playing || !currentSrc || mediaError?.code === 1) {
      return
    }

    const errorMessage = mediaError
      ? `Audio playback error${mediaError.code ? ` (code ${mediaError.code})` : ''}${mediaError.message ? `: ${mediaError.message}` : ''}`
      : 'Audio playback error.'

    console.warn('AudioPlayer: native audio element error', {
      code: mediaError?.code,
      message: mediaError?.message,
      currentSrc,
    })

    setStreamState('error', errorMessage)
  }

  return (
    <div className="shrink-0 bg-gray-900 border-t border-gray-800 px-4 py-2 flex items-center gap-4">
      {/* Hidden audio element */}
      {/* eslint-disable-next-line jsx-a11y/media-has-caption */}
      <audio ref={audioRef} preload="none" className="hidden" onError={reportAudioError} />

      {/* Play / Stop */}
      <button
        onClick={() => {
          if (playing) {
            stop()
          } else {
            // Start streaming all channels (or the channel set by play() from NowPlaying)
            play(channelUuid ?? null)
          }
        }}
        className="w-8 h-8 rounded-full bg-blue-600 hover:bg-blue-500 flex items-center justify-center text-white transition-colors"
        title={playing ? 'Stop (k)' : 'Play (k)'}
        aria-label={playing ? 'Stop playback' : 'Play'}
        aria-pressed={playing}
      >
        {playing ? (
          // Stop icon (square)
          <svg viewBox="0 0 16 16" className="w-4 h-4 fill-current">
            <rect x="3" y="3" width="10" height="10" />
          </svg>
        ) : (
          // Play icon (triangle)
          <svg viewBox="0 0 16 16" className="w-4 h-4 fill-current">
            <polygon points="4,2 14,8 4,14" />
          </svg>
        )}
      </button>

      {/* Channel indicator */}
      <div className="flex-1 min-w-0">
        {playing && channelLabel ? (
          <>
            <span className="text-sm text-gray-200 truncate block">{channelLabel}</span>
            {statusLabel && (
              <span className={`text-xs truncate block ${streamStatus === 'error' ? 'text-red-400' : 'text-gray-500'}`}>
                {statusLabel}
              </span>
            )}
          </>
        ) : (
          <span className="text-sm text-gray-500">Audio Player</span>
        )}
      </div>

      {/* Mute toggle */}
      <button
        onClick={() => setMuted(!muted)}
        aria-label={muted ? 'Unmute' : 'Mute'}
        className="text-gray-400 hover:text-white transition-colors"
        title={muted ? 'Unmute (m)' : 'Mute (m)'}
      >
        {muted ? (
          <svg viewBox="0 0 20 20" className="w-5 h-5 fill-current">
            <path d="M9 4L4 8H1v4h3l5 4V4zm8.07 1.93a1 1 0 00-1.41 0L13 8.59l-2.66-2.66a1 1 0 00-1.41 1.41L11.59 10l-2.66 2.66a1 1 0 001.41 1.41L13 11.41l2.66 2.66a1 1 0 001.41-1.41L14.41 10l2.66-2.66a1 1 0 000-1.41z" />
          </svg>
        ) : (
          <svg viewBox="0 0 20 20" className="w-5 h-5 fill-current">
            <path d="M9 4L4 8H1v4h3l5 4V4zm2 2.93a5 5 0 010 6.14M14 4.07a8 8 0 010 11.86" stroke="currentColor" strokeWidth="1.5" fill="none" strokeLinecap="round" />
          </svg>
        )}
      </button>

      {/* Volume slider */}
      <input
        type="range"
        min={0}
        max={1}
        step={0.02}
        value={muted ? 0 : volume}
        aria-label="Volume"
        aria-valuetext={`${Math.round((muted ? 0 : volume) * 100)}%`}
        onChange={e => {
          const v = parseFloat(e.target.value)
          setVolume(v)
          if (v > 0 && muted) setMuted(false)
        }}
        className="w-24 accent-blue-500 cursor-pointer"
        title={`Volume ${Math.round((muted ? 0 : volume) * 100)}%`}
      />

      {/* Stream-all quick-start */}
      {!playing && (
        <button
          onClick={() => play(null)}
          className="text-xs text-gray-400 hover:text-white transition-colors whitespace-nowrap"
          title="Stream all active channels"
        >
          Stream All
        </button>
      )}
    </div>
  )
}
