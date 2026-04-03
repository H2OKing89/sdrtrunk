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
  return (
    <div className="flex flex-wrap items-center gap-x-6 gap-y-2 text-sm text-gray-400">
      {/* dB floor */}
      <label className="flex items-center gap-2">
        <span className="w-16 text-right shrink-0">Min dB</span>
        <input
          type="range"
          min="-196"
          max={Math.min(-20, maxDb - 1)}
          step="1"
          value={minDb}
          onChange={(e) => onMinDbChange(Number(e.target.value))}
          className="w-28 accent-cyan-400"
        />
        <span className="w-12 tabular-nums">{minDb} dB</span>
      </label>

      {/* dB ceiling */}
      <label className="flex items-center gap-2">
        <span className="w-16 text-right shrink-0">Max dB</span>
        <input
          type="range"
          min={Math.max(-60, minDb + 1)}
          max="0"
          step="1"
          value={maxDb}
          onChange={(e) => onMaxDbChange(Number(e.target.value))}
          className="w-28 accent-cyan-400"
        />
        <span className="w-12 tabular-nums">{maxDb} dB</span>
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
