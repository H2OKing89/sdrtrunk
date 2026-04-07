import { useEffect, useId, useRef, type KeyboardEvent, type ReactNode } from 'react'

interface ConfirmationModalProps {
  title: string
  description: ReactNode
  confirmLabel?: string
  confirmBusyLabel?: string
  cancelLabel?: string
  confirmBusy?: boolean
  errorMessage?: string | null
  restoreFocusTo?: HTMLElement | null
  onConfirm: () => void
  onCancel: () => void
}

export function ConfirmationModal({
  title,
  description,
  confirmLabel = 'Delete',
  confirmBusyLabel,
  cancelLabel = 'Cancel',
  confirmBusy = false,
  errorMessage = null,
  restoreFocusTo = null,
  onConfirm,
  onCancel,
}: ConfirmationModalProps) {
  const titleId = useId()
  const descriptionId = useId()
  const confirmButtonRef = useRef<HTMLButtonElement | null>(null)
  const cancelButtonRef = useRef<HTMLButtonElement | null>(null)
  const restoreFocusToRef = useRef(restoreFocusTo)
  const busyConfirmLabel = confirmBusyLabel ?? `${confirmLabel}…`

  // Keep the ref current so the cleanup always focuses the latest element.
  restoreFocusToRef.current = restoreFocusTo

  useEffect(() => {
    cancelButtonRef.current?.focus()

    return () => {
      restoreFocusToRef.current?.focus()
    }
  }, [])

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape') {
      event.preventDefault()
      event.stopPropagation()
      onCancel()
      return
    }

    if (event.key !== 'Tab' || !confirmButtonRef.current || !cancelButtonRef.current) {
      return
    }

    const activeElement = document.activeElement
    if (!event.shiftKey && activeElement === confirmButtonRef.current) {
      event.preventDefault()
      cancelButtonRef.current.focus()
    } else if (event.shiftKey && activeElement === cancelButtonRef.current) {
      event.preventDefault()
      confirmButtonRef.current.focus()
    } else if (event.shiftKey && activeElement === confirmButtonRef.current) {
      event.preventDefault()
      cancelButtonRef.current.focus()
    } else if (!event.shiftKey && activeElement === cancelButtonRef.current) {
      event.preventDefault()
      confirmButtonRef.current.focus()
    } else if (activeElement !== confirmButtonRef.current && activeElement !== cancelButtonRef.current) {
      event.preventDefault()
      if (event.shiftKey) {
        cancelButtonRef.current.focus()
      } else {
        confirmButtonRef.current.focus()
      }
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60" onClick={onCancel}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descriptionId}
        tabIndex={-1}
        onClick={(event) => event.stopPropagation()}
        onKeyDown={handleKeyDown}
        className="w-full max-w-sm rounded-lg border border-gray-700 bg-gray-900 p-6 mx-4"
      >
        <h2 id={titleId} className="text-white mb-1 text-base font-semibold">{title}</h2>
        <div id={descriptionId} className="text-gray-400 text-sm mb-4 wrap-break-word">{description}</div>
        <div className="flex gap-3">
          <button
            ref={confirmButtonRef}
            onClick={onConfirm}
            disabled={confirmBusy}
            aria-busy={confirmBusy || undefined}
            className="flex-1 py-2 bg-red-600 hover:bg-red-500 disabled:opacity-50 text-white rounded-md text-sm font-medium"
          >
            {confirmBusy ? busyConfirmLabel : confirmLabel}
          </button>
          <button
            ref={cancelButtonRef}
            onClick={onCancel}
            className="flex-1 py-2 bg-gray-700 hover:bg-gray-600 text-white rounded-md text-sm font-medium"
          >
            {cancelLabel}
          </button>
        </div>
        {errorMessage && (
          <p className="text-red-400 text-xs mt-2" role="alert">{errorMessage}</p>
        )}
      </div>
    </div>
  )
}