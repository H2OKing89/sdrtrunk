import { useEffect, useMemo, useRef } from 'react'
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
  const runningRef = useRef(false)
  const hasFrameRef = useRef(false)
  const renderRef = useRef<() => void>(() => {})
  const sizeRef = useRef({ width: 0, height: 0, dpr: 1 })
  const smoothingFactor = useMemo(() => Math.max(0, Math.min(0.999, smoothing)), [smoothing])
  const latestFrame = useSpectrumStore((s) => s.latestFrame)
  const spectrumStatus = useSpectrumStore((s) => s.status)
  const latestFrameRef = useRef(latestFrame)

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return

    const ctx = canvas.getContext('2d')
    if (!ctx) return

    const render = () => {
      rafRef.current = null

      if (!runningRef.current) {
        return
      }

      const frame = latestFrameRef.current
      if (!frame) {
        rafRef.current = requestAnimationFrame(renderRef.current)
        return
      }

      const { bins } = frame
      const n = bins.length
      if (n === 0) {
        rafRef.current = requestAnimationFrame(renderRef.current)
        return
      }

      const { width: w, height: h, dpr } = sizeRef.current
      if (w <= 0 || h <= 0) {
        rafRef.current = requestAnimationFrame(renderRef.current)
        return
      }

      const dbRange = maxDb - minDb
      if (dbRange <= 0) {
        rafRef.current = requestAnimationFrame(renderRef.current)
        return
      }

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
      const startDb = Math.floor(minDb / 10) * 10
      const endDb = Math.ceil(maxDb / 10) * 10

      for (let db = startDb; db <= endDb; db += 10) {
        const y = Math.round(((maxDb - db) / dbRange) * h) + 0.5
        ctx.beginPath()
        ctx.moveTo(0, y)
        ctx.lineTo(w, y)
        ctx.stroke()
      }

      // FFT line
      ctx.strokeStyle = lineColor
      ctx.lineWidth = dpr

      const spectrumPath = new Path2D()
      const denom = n > 1 ? n - 1 : 1
      for (let i = 0; i < n; i++) {
        const x = (i / denom) * w
        const db = Math.max(minDb, Math.min(maxDb, smoothed[i]))
        const y = ((maxDb - db) / dbRange) * h
        if (i === 0) spectrumPath.moveTo(x, y)
        else spectrumPath.lineTo(x, y)
      }
      ctx.stroke(spectrumPath)

      // Fill below line
      const fillPath = new Path2D(spectrumPath)
      fillPath.lineTo(w, h)
      fillPath.lineTo(0, h)
      fillPath.closePath()
      ctx.globalAlpha = 0.133
      ctx.fillStyle = lineColor
      ctx.fill(fillPath)
      ctx.globalAlpha = 1

      if (runningRef.current) {
        rafRef.current = requestAnimationFrame(renderRef.current)
      }
    }

    renderRef.current = render

    return () => {
      renderRef.current = () => {
        rafRef.current = null
      }
      runningRef.current = false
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
    if (latestFrame !== null) {
      hasFrameRef.current = true
    }
    // Restart the RAF loop if a new frame arrives and the loop has stalled.
    if (hasFrameRef.current && runningRef.current && rafRef.current === null) {
      rafRef.current = requestAnimationFrame(renderRef.current)
    }
  }, [latestFrame])

  useEffect(() => {
    const shouldRun = spectrumStatus === 'connecting' || spectrumStatus === 'connected'
    runningRef.current = shouldRun

    if (shouldRun && rafRef.current === null && hasFrameRef.current) {
      rafRef.current = requestAnimationFrame(renderRef.current)
    }

    if (!shouldRun && rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current)
      rafRef.current = null
    }

    return () => {
      runningRef.current = false
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current)
        rafRef.current = null
      }
    }
  }, [spectrumStatus])

  return <canvas ref={canvasRef} className={className} style={{ width: '100%', height: '100%' }} />
}
