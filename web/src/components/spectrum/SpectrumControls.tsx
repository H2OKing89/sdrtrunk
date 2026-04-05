import { useEffect, useRef } from 'react'

interface Props {
  minDb: number
  maxDb: number
  smoothing: number
  onMinDbChange: (v: number) => void
  onMaxDbChange: (v: number) => void
  onSmoothingChange: (v: number) => void
}

/**
 * Compact control strip for the spectrum / waterfall display.
 *
 * Exposes range controls for the dB display window and the FFT smoothing factor.
 * All state is lifted to the parent ({@link SpectrumView}) to keep canvas components
 * purely display-oriented.
 */
export function SpectrumControls({
  minDb,
  maxDb,
  smoothing,
  onMinDbChange,
  onMaxDbChange,
  onSmoothingChange,
}: Props) {
  const minFloor = -196
  const maxCeiling = 0
  // Preserve the invariant min < max with at least a 1 dB gap: minDbMax keeps the adjusted
  // minimum below maxDb - 1, and maxDbMin keeps the adjusted maximum above minDb + 1.
  const minDbMax = Math.max(minFloor, Math.min(maxCeiling - 1, maxDb - 1))
  const maxDbMin = Math.min(maxCeiling, Math.max(minFloor + 1, minDb + 1))
  const safeMinDb = Math.max(minFloor, Math.min(minDb, minDbMax))
  const safeMaxDb = Math.min(maxCeiling, Math.max(maxDb, maxDbMin))

  // Keep refs current so the effect below does not need the callbacks in its dependency array,
  // preventing spurious re-runs when parents pass new function references on every render.
  const onMinDbChangeRef = useRef(onMinDbChange)
  const onMaxDbChangeRef = useRef(onMaxDbChange)
  const correctionAppliedRef = useRef<{ min: string | null; max: string | null }>({
    min: null,
    max: null,
  })

  useEffect(() => {
    onMinDbChangeRef.current = onMinDbChange
    onMaxDbChangeRef.current = onMaxDbChange
  }, [onMinDbChange, onMaxDbChange])

  useEffect(() => {
    if (safeMinDb !== minDb) {
      const minToken = `${minDb}->${safeMinDb}`
      if (correctionAppliedRef.current.min !== minToken) {
        correctionAppliedRef.current.min = minToken
        onMinDbChangeRef.current(safeMinDb)
      }
    } else {
      correctionAppliedRef.current.min = null
    }

    if (safeMaxDb !== maxDb) {
      const maxToken = `${maxDb}->${safeMaxDb}`
      if (correctionAppliedRef.current.max !== maxToken) {
        correctionAppliedRef.current.max = maxToken
        onMaxDbChangeRef.current(safeMaxDb)
      }
    } else {
      correctionAppliedRef.current.max = null
    }
  }, [maxDb, minDb, safeMaxDb, safeMinDb])

  return (
    <div className="flex flex-wrap items-center gap-x-6 gap-y-2 text-sm text-gray-400">
      {/* dB floor */}
      <label className="flex items-center gap-2">
        <span className="w-16 text-right shrink-0">Min dB</span>
        <input
          type="range"
          min={minFloor}
          max={minDbMax}
          step="1"
          value={safeMinDb}
          onChange={(e) => onMinDbChange(Number(e.target.value))}
          className="w-28 accent-cyan-400"
        />
        <span className="w-12 tabular-nums">{safeMinDb} dB</span>
      </label>

      {/* dB ceiling */}
      <label className="flex items-center gap-2">
        <span className="w-16 text-right shrink-0">Max dB</span>
        <input
          type="range"
          min={maxDbMin}
          max={maxCeiling}
          step="1"
          value={safeMaxDb}
          onChange={(e) => onMaxDbChange(Number(e.target.value))}
          className="w-28 accent-cyan-400"
        />
        <span className="w-12 tabular-nums">{safeMaxDb} dB</span>
      </label>

      {/* Smoothing */}
      <label className="flex items-center gap-2">
        <span className="w-16 text-right shrink-0">Smooth</span>
        <input
          type="range"
          min="0"
          max="0.95"
          step="0.05"
          value={smoothing}
          onChange={(e) => onSmoothingChange(Number(e.target.value))}
          className="w-28 accent-cyan-400"
        />
        <span className="w-12 tabular-nums">{Math.round(smoothing * 100)}%</span>
      </label>
    </div>
  )
}
