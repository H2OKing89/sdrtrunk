import { useRef, useEffect } from 'react'
import { useSpectrumStore } from '../../store/spectrumStore'

interface Props {
  /** Minimum dB value (default −120). */
  minDb?: number
  /** Maximum dB value (default 0). */
  maxDb?: number
  /** Number of waterfall rows to keep (default 200). */
  rows?: number
  className?: string
}

function dbToColor(db: number, minDb: number, maxDb: number): [number, number, number] {
  const t = maxDb === minDb ? 0.5 : Math.max(0, Math.min(1, (db - minDb) / (maxDb - minDb)))
  if (t < 0.25) {
    const s = t / 0.25
    return [0, Math.round(s * 100), Math.round(128 + s * 127)]
  }
  if (t < 0.5) {
    const s = (t - 0.25) / 0.25
    return [0, Math.round(100 + s * 155), 255]
  }
  if (t < 0.75) {
    const s = (t - 0.5) / 0.25
    return [Math.round(s * 255), 255, Math.round(255 - s * 255)]
  }

  const s = (t - 0.75) / 0.25
  return [255, Math.round(255 - s * 255), 0]
}

/**
 * Canvas-based waterfall display.
 *
 * On each animation frame, if a new FFT frame has arrived, the existing image is scrolled
 * down one row and the newest spectrum line is painted at the top using a colour map that
 * maps the dB range (minDb … maxDb) to a blue → green → yellow → red gradient.
 *
 * All drawing happens via `useRef` + `requestAnimationFrame` — no React state is used for
 * pixel data.
 */
export function WaterfallCanvas({ minDb = -120, maxDb = 0, rows = 200, className }: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const offscreenRef = useRef<HTMLCanvasElement | null>(null)
  const offscreenContextRef = useRef<CanvasRenderingContext2D | null>(null)
  const rafRef = useRef<number | null>(null)
  const sizeRef = useRef({ width: 0, height: 0 })
  const latestFrame = useSpectrumStore((s) => s.latestFrame)
  const latestFrameRef = useRef(latestFrame)
  const lastFrameIdRef = useRef<object | null>(null)

  useEffect(() => {
    latestFrameRef.current = latestFrame
  }, [latestFrame])

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return

    const updateSize = () => {
      const rect = canvas.getBoundingClientRect()
      const dpr = window.devicePixelRatio || 1
      const width = Math.max(0, Math.round(rect.width * dpr))
      const height = Math.max(0, Math.round(rect.height * dpr))
      sizeRef.current = { width, height }
    }

    updateSize()
    const observer = new ResizeObserver(updateSize)
    observer.observe(canvas)

    return () => {
      observer.disconnect()
    }
  }, [])

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    if (!offscreenRef.current) {
      offscreenRef.current = document.createElement('canvas')
    }

    const render = () => {
      rafRef.current = requestAnimationFrame(render)

      const frame = latestFrameRef.current
      if (!frame || frame === lastFrameIdRef.current) return
      lastFrameIdRef.current = frame

      const { bins } = frame
      const n = bins.length
      if (n === 0) return

      const { width: w, height: h } = sizeRef.current
      if (w <= 0 || h <= 0) return

      if (canvas.width !== w || canvas.height !== h) {
        canvas.width = w
        canvas.height = h
      }

      const offscreen = offscreenRef.current
      if (!offscreen) return
      const offscreenSizeChanged = offscreen.width !== w || offscreen.height !== rows
      if (offscreenSizeChanged || offscreenContextRef.current === null) {
        let restoreCanvas: HTMLCanvasElement | null = null

        if (offscreenSizeChanged && offscreen.width > 0 && offscreen.height > 0) {
          restoreCanvas = document.createElement('canvas')
          restoreCanvas.width = offscreen.width
          restoreCanvas.height = offscreen.height
          const restoreContext = restoreCanvas.getContext('2d')
          if (restoreContext) {
            restoreContext.drawImage(offscreen, 0, 0)
          } else {
            restoreCanvas = null
          }
        }

        offscreen.width = w
        offscreen.height = rows
        offscreenContextRef.current = offscreen.getContext('2d')
        if (!offscreenContextRef.current) return

        if (restoreCanvas) {
          offscreenContextRef.current.clearRect(0, 0, w, rows)
          offscreenContextRef.current.drawImage(
            restoreCanvas,
            0,
            0,
            restoreCanvas.width,
            restoreCanvas.height,
            0,
            0,
            w,
            rows,
          )
          restoreCanvas.width = 0
          restoreCanvas.height = 0
          restoreCanvas = null
        }
      }

      const bufferContext = offscreenContextRef.current
      if (!bufferContext) return

      // Build the new top row as an ImageData from the same buffer context we write into.
      const rowData = bufferContext.createImageData(w, 1)
      for (let x = 0; x < w; x++) {
        const binIdx = Math.min(n - 1, Math.floor((x / w) * n))
        const db = bins[binIdx] ?? minDb
        const [r, g, b] = dbToColor(db, minDb, maxDb)
        const idx = x * 4
        rowData.data[idx] = r
        rowData.data[idx + 1] = g
        rowData.data[idx + 2] = b
        rowData.data[idx + 3] = 255
      }

      // Scroll existing waterfall down by one row (GPU blit — avoids getImageData/putImageData round-trip)
      if (rows > 1) {
        bufferContext.drawImage(offscreen, 0, 0, w, rows - 1, 0, 1, w, rows - 1)
      }
      bufferContext.putImageData(rowData, 0, 0)

      // Draw offscreen buffer stretched to fill the canvas height
      ctx.drawImage(offscreen, 0, 0, w, rows, 0, 0, w, h)
    }

    rafRef.current = requestAnimationFrame(render)
    return () => {
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current)
        rafRef.current = null
      }

      if (offscreenRef.current) {
        offscreenRef.current.width = 0
        offscreenRef.current.height = 0
      }

      offscreenRef.current = null
      offscreenContextRef.current = null
    }
  }, [minDb, maxDb, rows])

  return <canvas ref={canvasRef} className={className} style={{ width: '100%', height: '100%' }} />
}
