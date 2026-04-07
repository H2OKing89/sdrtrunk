import { useEffect } from 'react'
import { useAudioStore } from '../store/audioStore'

function isEditableTarget(el: EventTarget | null): boolean {
  if (!(el instanceof HTMLElement)) return false
  const tag = el.tagName.toLowerCase()
  return (
    tag === 'input' ||
    tag === 'textarea' ||
    tag === 'select' ||
    el.isContentEditable
  )
}

/**
 * Global keyboard shortcuts for the audio player.
 *
 * Shortcuts are suppressed when the user is typing in a form control or when
 * a modifier key (Ctrl, Meta, Alt) is held, so they do not conflict with OS
 * or browser built-in key bindings.
 *
 *   k — toggle audio play / stop
 *   m — toggle mute
 */
export function useKeyboardShortcuts() {
  const playing     = useAudioStore(s => s.playing)
  const muted       = useAudioStore(s => s.muted)
  const channelUuid = useAudioStore(s => s.channelUuid)
  const play        = useAudioStore(s => s.play)
  const stop        = useAudioStore(s => s.stop)
  const setMuted    = useAudioStore(s => s.setMuted)

  useEffect(() => {
    function onKeyDown(event: KeyboardEvent) {
      if (isEditableTarget(event.target)) return
      if (event.metaKey || event.ctrlKey || event.altKey) return

      switch (event.key) {
        case 'k':
          event.preventDefault()
          if (playing) {
            stop()
          } else {
            play(channelUuid ?? null)
          }
          break

        case 'm':
          event.preventDefault()
          setMuted(!muted)
          break

        default:
          return
      }
    }

    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [playing, muted, channelUuid, play, stop, setMuted])
}
