import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import { toPng } from 'html-to-image'

interface CaptureViewButtonProps {
  targetRef: RefObject<HTMLElement | null>
  fileName: string
  label?: string
  className?: string
}

function buildCaptureFileName(fileName: string) {
  const base = fileName && fileName.trim() ? fileName.trim() : 'capture'
  const timestamp = new Date().toISOString().replace(/[:.]/g, '-')
  return `${base}-${timestamp}.png`
}

export function CaptureViewButton({
  targetRef,
  fileName,
  label = 'Capture PNG',
  className = '',
}: CaptureViewButtonProps) {
  const [isCapturing, setIsCapturing] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const clearErrorTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

  const clearErrorTimer = useCallback(() => {
    if (clearErrorTimerRef.current !== null) {
      clearTimeout(clearErrorTimerRef.current)
      clearErrorTimerRef.current = null
    }
  }, [])

  useEffect(() => {
    clearErrorTimer()
    setError(null)

    return () => {
      clearErrorTimer()
    }
  }, [targetRef])

  const handleCapture = useCallback(async () => {
    const target = targetRef.current
    if (!target || isCapturing) {
      return
    }

    clearErrorTimer()
    setIsCapturing(true)
    setError(null)

    try {
      const dataUrl = await toPng(target, {
        backgroundColor: '#030712',
        cacheBust: true,
        pixelRatio: window.devicePixelRatio || 2,
        filter: (node) => !(node instanceof HTMLElement && node.dataset.captureIgnore === 'true'),
      })

      const link = document.createElement('a')
      link.href = dataUrl
      link.download = buildCaptureFileName(fileName)
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
    } catch (captureError) {
      console.warn('CaptureViewButton: failed to capture PNG', captureError)
      setError('Capture failed')
      clearErrorTimerRef.current = setTimeout(() => {
        setError(null)
        clearErrorTimerRef.current = null
      }, 4_000)
    } finally {
      setIsCapturing(false)
    }
  }, [clearErrorTimer, fileName, isCapturing, targetRef])

  return (
    <div data-capture-ignore="true" className={`flex items-center gap-2 ${className}`.trim()}>
      <button
        type="button"
        onClick={() => { void handleCapture() }}
        disabled={isCapturing}
        className="rounded-lg border border-gray-700 bg-gray-900 px-3 py-1.5 text-xs font-medium text-gray-200 transition hover:border-blue-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-50"
      >
        {isCapturing ? 'Capturing…' : label}
      </button>
      {error && <span className="text-xs text-red-400">{error}</span>}
    </div>
  )
}