import { useRef, useEffect } from 'react'
import { useSpectrumStore } from '../../store/spectrumStore'

interface Props {
  /** Minimum dB value for the y-axis (default −120). */
  minDb?: number
  /** Maximum dB value for the y-axis (default 0). */
  maxDb?: number
  /** Line colour (default '#22d3ee' — cyan-400). */
  lineColor?: string
  /** Background fill colour (default '#030712' — gray-950). */
  bgColor?: string
  /** Grid line colour (default '#1f2937' — gray-800). */
  gridColor?: string
  /** FFT smoothing factor 0–1 (default 0.6).  Higher = more smoothing. */
  smoothing?: number
  className?: string
}

/**
 * Canvas-based FFT spectrum line display.
 *
 * Pulls the latest frame from {@link useSpectrumStore} and renders it directly to a
 * `<canvas>` element via `requestAnimationFrame` — no React state is used for pixel data.
 */
export function SpectrumCanvas({
  minDb = -120,
  maxDb = 0,
  lineColor = '#22d3ee',
  bgColor = '#030712',
  gridColor = '#1f2937',
  smoothing = 0.6,
  className,
}: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const smoothedRef = useRef<Float32Array | null>(null)
  const rafRef = useRef<number | null>(null)
  const renderRef = useRef<() => void>(() => {
    rafRef.current = null
  })
  const sizeRef = useRef({ width: 0, height: 0, dpr: 1 })
  const smoothingFactor = Math.max(0, Math.min(0.999, smoothing))
  const latestFrame = useSpectrumStore((s) => s.latestFrame)
  const latestFrameRef = useRef(latestFrame)

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return

    const ctx = canvas.getContext('2d')
    if (!ctx) return

    const scheduleRender = () => {
      if (rafRef.current === null) {
        rafRef.current = requestAnimationFrame(render)
      }
    }

    const render = () => {
      rafRef.current = null

      const frame = latestFrameRef.current
      if (!frame) return

      const { bins } = frame
      const n = bins.length
      if (n === 0) return

      const { width: w, height: h, dpr } = sizeRef.current
      if (w <= 0 || h <= 0) return

      const dbRange = maxDb - minDb
      if (dbRange <= 0) return

      // Smooth
      let smoothed = smoothedRef.current
      if (!smoothed || smoothed.length !== n) {
        smoothed = new Float32Array(bins)
        smoothedRef.current = smoothed
      } else {
        const α = 1 - smoothingFactor
        for (let i = 0; i < n; i++) {
          smoothed[i] = smoothingFactor * smoothed[i] + α * bins[i]
        }
      }

      // Background
      ctx.fillStyle = bgColor
      ctx.fillRect(0, 0, w, h)

      // Grid lines every 10 dB
      ctx.strokeStyle = gridColor
      ctx.lineWidth = 1
      for (let db = minDb; db <= maxDb; db += 10) {
        const y = Math.round(((maxDb - db) / dbRange) * h) + 0.5
        ctx.beginPath()
        ctx.moveTo(0, y)
        ctx.lineTo(w, y)
        ctx.stroke()
      }

      // FFT line
      ctx.strokeStyle = lineColor
      ctx.lineWidth = dpr
      ctx.beginPath()
      const denom = n > 1 ? n - 1 : 1
      for (let i = 0; i < n; i++) {
        const x = (i / denom) * w
        const db = Math.max(minDb, Math.min(maxDb, smoothed[i]))
        const y = ((maxDb - db) / dbRange) * h
        if (i === 0) ctx.moveTo(x, y)
        else ctx.lineTo(x, y)
      }
      ctx.stroke()

      // Fill below line
      ctx.beginPath()
      for (let i = 0; i < n; i++) {
        const x = (i / denom) * w
        const db = Math.max(minDb, Math.min(maxDb, smoothed[i]))
        const y = ((maxDb - db) / dbRange) * h
        if (i === 0) ctx.moveTo(x, y)
        else ctx.lineTo(x, y)
      }
      ctx.lineTo(w, h)
      ctx.lineTo(0, h)
      ctx.closePath()
      ctx.globalAlpha = 0.133
      ctx.fillStyle = lineColor
      ctx.fill()
      ctx.globalAlpha = 1

      scheduleRender()
    }

    renderRef.current = render
    scheduleRender()

    return () => {
      renderRef.current = () => {
        rafRef.current = null
      }
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current)
        rafRef.current = null
      }
    }
  }, [minDb, maxDb, lineColor, bgColor, gridColor, smoothingFactor])

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return

    const updateSize = () => {
      const rect = canvas.getBoundingClientRect()
      const dpr = window.devicePixelRatio || 1
      const width = Math.max(0, Math.round(rect.width * dpr))
      const height = Math.max(0, Math.round(rect.height * dpr))

      sizeRef.current = { width, height, dpr }

      if (width > 0 && height > 0 && (canvas.width !== width || canvas.height !== height)) {
        canvas.width = width
        canvas.height = height
        smoothedRef.current = null
      }

      if (width > 0 && height > 0 && rafRef.current === null) {
        rafRef.current = requestAnimationFrame(renderRef.current)
      }
    }

    updateSize()
    const observer = new ResizeObserver(updateSize)
    observer.observe(canvas)

    return () => {
      observer.disconnect()
    }
  }, [])

  // Keep ref in sync without triggering re-renders, and restart the loop when a new frame arrives
  // after an earlier guard exit stopped scheduling RAF callbacks.
  useEffect(() => {
    latestFrameRef.current = latestFrame

    if (latestFrame && rafRef.current === null) {
      rafRef.current = requestAnimationFrame(renderRef.current)
    }
  }, [latestFrame])

  return <canvas ref={canvasRef} className={className} style={{ width: '100%', height: '100%' }} />
}
