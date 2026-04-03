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
  const rafRef = useRef<number | null>(null)
  const latestFrame = useSpectrumStore((s) => s.latestFrame)
  const latestFrameRef = useRef(latestFrame)
  const lastFrameIdRef = useRef<object | null>(null)

  useEffect(() => {
    latestFrameRef.current = latestFrame
  }, [latestFrame])

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    // Offscreen buffer holding the current waterfall image rows
    let offscreen: HTMLCanvasElement = document.createElement('canvas')
    let offCtx = offscreen.getContext('2d')!

    const dbToColor = (db: number): [number, number, number] => {
      const t = maxDb === minDb ? 0.5 : Math.max(0, Math.min(1, (db - minDb) / (maxDb - minDb)))
      if (t < 0.25) {
        const s = t / 0.25
        return [0, Math.round(s * 100), Math.round(128 + s * 127)]
      } else if (t < 0.5) {
        const s = (t - 0.25) / 0.25
        return [0, Math.round(100 + s * 155), 255]
      } else if (t < 0.75) {
        const s = (t - 0.5) / 0.25
        return [Math.round(s * 255), 255, Math.round(255 - s * 255)]
      } else {
        const s = (t - 0.75) / 0.25
        return [255, Math.round(255 - s * 255), 0]
      }
    }

    const render = () => {
      rafRef.current = requestAnimationFrame(render)

      const frame = latestFrameRef.current
      if (!frame || frame === lastFrameIdRef.current) return
      lastFrameIdRef.current = frame

      const { bins } = frame
      const n = bins.length

      const dpr = window.devicePixelRatio || 1
      const rect = canvas.getBoundingClientRect()
      const w = Math.round(rect.width * dpr)
      const h = Math.round(rect.height * dpr)

      if (canvas.width !== w || canvas.height !== h) {
        canvas.width = w
        canvas.height = h
        offscreen.width = w
        offscreen.height = rows
        offCtx = offscreen.getContext('2d')!
      }

      // Build the new top row as an ImageData
      const rowData = ctx.createImageData(w, 1)
      for (let x = 0; x < w; x++) {
        const binIdx = Math.floor((x / w) * n)
        const db = bins[binIdx] ?? minDb
        const [r, g, b] = dbToColor(db)
        const idx = x * 4
        rowData.data[idx] = r
        rowData.data[idx + 1] = g
        rowData.data[idx + 2] = b
        rowData.data[idx + 3] = 255
      }

      // Scroll existing waterfall down by one row (GPU blit — avoids getImageData/putImageData round-trip)
      offCtx.drawImage(offscreen, 0, 0, w, rows - 1, 0, 1, w, rows - 1)
      offCtx.putImageData(rowData, 0, 0)

      // Draw offscreen buffer stretched to fill the canvas height
      ctx.drawImage(offscreen, 0, 0, w, rows, 0, 0, w, h)
    }

    rafRef.current = requestAnimationFrame(render)
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current)
    }
  }, [minDb, maxDb, rows])

  return <canvas ref={canvasRef} className={className} style={{ width: '100%', height: '100%' }} />
}
