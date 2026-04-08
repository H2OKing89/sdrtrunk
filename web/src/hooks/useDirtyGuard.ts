import { useCallback, useEffect, useRef, useState } from 'react'
import { useBlocker } from 'react-router-dom'

interface DirtyGuardResult {
  /** Whether a navigation attempt is pending confirmation. */
  navigationConfirmOpen: boolean
  /** Call this to allow the blocked navigation to proceed. */
  confirmNavigation: () => void
  /** Call this to cancel the blocked navigation and stay on the page. */
  cancelNavigation: () => void
}

/**
 * Blocks in-app navigation (via useBlocker) and browser tab close/reload
 * (via beforeunload) when `isDirty` is true. Returns helpers to render a
 * confirmation modal.
 */
export function useDirtyGuard(isDirty: boolean): DirtyGuardResult {
  // Keep a ref for the blocker predicate so it always reads the latest value
  // without needing to re-register the blocker on every render.
  const isDirtyRef = useRef(isDirty)
  isDirtyRef.current = isDirty

  const [navigationConfirmOpen, setNavigationConfirmOpen] = useState(false)

  const isDirtyPredicate = useCallback(() => isDirtyRef.current, [])
  const blocker = useBlocker(isDirtyPredicate)

  useEffect(() => {
    if (blocker.state === 'blocked') {
      setNavigationConfirmOpen(true)
    } else {
      setNavigationConfirmOpen(false)
    }
  }, [blocker.state])

  useEffect(() => {
    if (!isDirty) {
      return undefined
    }

    const handleBeforeUnload = (event: BeforeUnloadEvent) => {
      event.preventDefault()
      event.returnValue = ''
    }

    window.addEventListener('beforeunload', handleBeforeUnload)
    return () => {
      window.removeEventListener('beforeunload', handleBeforeUnload)
    }
  }, [isDirty])

  const confirmNavigation = useCallback(() => {
    if (blocker.state === 'blocked') {
      blocker.proceed()
    }
    setNavigationConfirmOpen(false)
  }, [blocker])

  const cancelNavigation = useCallback(() => {
    if (blocker.state === 'blocked') {
      blocker.reset()
    }
    setNavigationConfirmOpen(false)
  }, [blocker])

  return { navigationConfirmOpen, confirmNavigation, cancelNavigation }
}
